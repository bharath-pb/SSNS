package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R13: same (asn_number, po_number, po_line) as an earlier accepted row in this file. */
public class DuplicateLineRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String asnNumber = row.get("asn_number");
        String poNumber = row.get("po_number");
        int lineNumber = FieldFormats.parseInt(row.get("po_line")).orElseThrow();
        if (ctx.isLineAlreadyAccepted(ValidationContext.lineKey(asnNumber, poNumber, lineNumber))) {
            return Optional.of(new RowReject(ReasonCode.DUPLICATE_LINE,
                    "ASN " + asnNumber + " already has an accepted row for " + poNumber + " line "
                            + lineNumber + " in this file.", "po_line", row.get("po_line")));
        }
        return Optional.empty();
    }
}
