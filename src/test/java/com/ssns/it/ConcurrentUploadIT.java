package com.ssns.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SYSTEM_DESIGN.md section 13: two different files racing against the same PO line must never
 * over-ship it. The line is locked {@code FOR UPDATE} per upload transaction (see
 * {@code PurchaseOrderLineRepository}), so the two uploads are serialized: whichever commits
 * first consumes the open quantity, and the other is rejected with QTY_EXCEEDS_OPEN.
 */
class ConcurrentUploadIT extends AbstractPostgresIT {

    private static final String PO_NUMBER = "PO-CONC-1";
    private static final int OPEN_QTY = 20;
    private static final int QTY_PER_UPLOAD = 15; // 2 x 15 = 30 > 20 open: cannot both be accepted

    @BeforeEach
    void seedDedicatedPurchaseOrder() {
        // A PO/line used only by this test, so it cannot collide with the fixed seed data
        // consumed by MessyFileIT / CleanFileIT regardless of test execution order.
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_order WHERE po_number = ?", Integer.class, PO_NUMBER);
        if (existing != null && existing > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO purchase_order (po_number, supplier_id, status, order_date, expected_date)
                SELECT ?, s.id, 'OPEN', DATE '2026-12-01', DATE '2026-12-20'
                FROM supplier s WHERE s.supplier_code = 'SUP-001'""", PO_NUMBER);
        jdbc.update("""
                INSERT INTO purchase_order_line (purchase_order_id, line_number, item_id, ordered_qty)
                SELECT po.id, 1, i.id, ?
                FROM purchase_order po, item i
                WHERE po.po_number = ? AND i.item_code = 'ITM-1001'""", OPEN_QTY, PO_NUMBER);
    }

    @Test
    void twoConcurrentUploadsAgainstTheSamePoLineNeverOverShip() throws Exception {
        MockMultipartFile fileA = csv("ASN-CONC-A", QTY_PER_UPLOAD);
        MockMultipartFile fileB = csv("ASN-CONC-B", QTY_PER_UPLOAD);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            Callable<MvcResult> taskA = () -> raceAndUpload(barrier, fileA);
            Callable<MvcResult> taskB = () -> raceAndUpload(barrier, fileB);

            List<Future<MvcResult>> futures = pool.invokeAll(List.of(taskA, taskB));
            int statusA = futures.get(0).get().getResponse().getStatus();
            int statusB = futures.get(1).get().getResponse().getStatus();

            // Exactly one upload is fully accepted (201/ACCEPTED) and the other is
            // partially/fully rejected for QTY_EXCEEDS_OPEN; never both fully accepted.
            assertThat(List.of(statusA, statusB)).containsExactlyInAnyOrder(201, 201);

            int shippedQty = shippedQty(PO_NUMBER, 1);
            assertThat(shippedQty).isEqualTo(QTY_PER_UPLOAD).isLessThanOrEqualTo(OPEN_QTY);

            int totalAccepted = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM shipment_line sl
                    JOIN purchase_order_line pol ON pol.id = sl.purchase_order_line_id
                    JOIN purchase_order po ON po.id = pol.purchase_order_id
                    WHERE po.po_number = ?""", Integer.class, PO_NUMBER);
            int totalRejectedQtyExceeded = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM shipment_reject WHERE reason_code = 'QTY_EXCEEDS_OPEN' "
                            + "AND asn_number IN ('ASN-CONC-A', 'ASN-CONC-B')", Integer.class);

            assertThat(totalAccepted).isEqualTo(1);
            assertThat(totalRejectedQtyExceeded).isEqualTo(1);
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private MvcResult raceAndUpload(CyclicBarrier barrier, MockMultipartFile file) throws Exception {
        barrier.await(10, TimeUnit.SECONDS);
        return upload("SUP-001", file).andReturn();
    }

    private static MockMultipartFile csv(String asnNumber, int quantity) {
        String content = "supplier_code,asn_number,po_number,po_line,item_code,quantity,uom,ship_date,"
                + "expected_delivery_date,carrier,tracking_number\n"
                + "SUP-001," + asnNumber + "," + PO_NUMBER + ",1,ITM-1001," + quantity
                + ",EA,2026-12-10,2026-12-15,DHL,TRK-" + asnNumber + "\n";
        return new MockMultipartFile("file", asnNumber + ".csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }
}
