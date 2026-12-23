package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.AsnHeaderSnapshot;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/**
 * R6: this row's header fields (supplier_code, ship_date, expected_delivery_date,
 * carrier, tracking_number) must match the ASN's reference header. The first row of
 * an ASN to reach this rule (i.e. the first to pass R1-R5) establishes that reference.
 */
public class HeaderConsistencyRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String asnNumber = row.get("asn_number");
        AsnHeaderSnapshot current = new AsnHeaderSnapshot(
                row.get("supplier_code").trim(),
                FieldFormats.parseIsoDate(row.get("ship_date")).orElseThrow(),
                FieldFormats.parseIsoDate(row.get("expected_delivery_date")).orElseThrow(),
                row.get("carrier").trim(),
                row.get("tracking_number").trim());

        Optional<AsnHeaderSnapshot> reference = ctx.getReferenceHeader(asnNumber);
        if (reference.isPresent()) {
            if (!reference.get().matches(current)) {
                return Optional.of(new RowReject(ReasonCode.HEADER_INCONSISTENT,
                        "ASN " + asnNumber + " header fields do not match its earlier rows in this file.",
                        "asn_number", asnNumber));
            }
            return Optional.empty();
        }
        ctx.setReferenceHeaderIfAbsent(asnNumber, current);
        return Optional.empty();
    }
}
