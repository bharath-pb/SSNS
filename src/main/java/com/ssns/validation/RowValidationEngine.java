package com.ssns.validation;

import com.ssns.config.UploadProperties;
import com.ssns.domain.PurchaseOrderLine;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.rules.AsnAlreadyExistsRule;
import com.ssns.validation.rules.DateRangeRule;
import com.ssns.validation.rules.DuplicateLineRule;
import com.ssns.validation.rules.FormatRule;
import com.ssns.validation.rules.HeaderConsistencyRule;
import com.ssns.validation.rules.ItemNotOnPoRule;
import com.ssns.validation.rules.PoLineNotFoundRule;
import com.ssns.validation.rules.PoNotFoundRule;
import com.ssns.validation.rules.PoNotOpenRule;
import com.ssns.validation.rules.PoSupplierMismatchRule;
import com.ssns.validation.rules.QtyExceedsOpenRule;
import com.ssns.validation.rules.QuantityRule;
import com.ssns.validation.rules.RequiredFieldRule;
import com.ssns.validation.rules.SupplierMismatchRule;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Runs rules R1-R14 in fixed order against one row, stopping at the first
 * failure (SYSTEM_DESIGN.md section 6.1, policy 3). If every rule passes, the
 * row is marked accepted in the {@link ValidationContext} so later rows in the
 * same file see its effect on R13 (duplicates) and R14 (open qty).
 */
@Component
public class RowValidationEngine {

    private final List<RowRule> rules;

    public RowValidationEngine(UploadProperties uploadProperties) {
        this.rules = List.of(
                new RequiredFieldRule(uploadProperties.requiredColumns()),
                new FormatRule(),
                new QuantityRule(),
                new DateRangeRule(),
                new SupplierMismatchRule(),
                new HeaderConsistencyRule(),
                new AsnAlreadyExistsRule(),
                new PoNotFoundRule(),
                new PoSupplierMismatchRule(),
                new PoNotOpenRule(),
                new PoLineNotFoundRule(),
                new ItemNotOnPoRule(),
                new DuplicateLineRule(),
                new QtyExceedsOpenRule());
    }

    /** Validates one row and, if accepted, records its effect on {@code ctx}. */
    public Optional<RowReject> validate(CsvRow row, ValidationContext ctx) {
        for (RowRule rule : rules) {
            Optional<RowReject> reject = rule.apply(row, ctx);
            if (reject.isPresent()) {
                return reject;
            }
        }
        accept(row, ctx);
        return Optional.empty();
    }

    private void accept(CsvRow row, ValidationContext ctx) {
        String asnNumber = row.get("asn_number");
        String poNumber = row.get("po_number");
        int lineNumber = FieldFormats.parseInt(row.get("po_line")).orElseThrow();
        int quantity = FieldFormats.parseInt(row.get("quantity")).orElseThrow();
        PurchaseOrderLine line = ctx.findPurchaseOrderLine(poNumber, lineNumber).orElseThrow();
        ctx.acceptRow(asnNumber, poNumber, lineNumber, line.getId(), quantity);
    }
}
