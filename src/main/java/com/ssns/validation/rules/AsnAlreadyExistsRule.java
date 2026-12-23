package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R7: the ASN already exists in the database for this supplier (uploaded in an earlier file). */
public class AsnAlreadyExistsRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String asnNumber = row.get("asn_number");
        if (ctx.asnExistsInDatabase(asnNumber)) {
            return Optional.of(new RowReject(ReasonCode.ASN_ALREADY_EXISTS,
                    "ASN " + asnNumber + " already exists for this supplier.", "asn_number", asnNumber));
        }
        return Optional.empty();
    }
}
