package com.errorocc8.smartstudentbudgettracker.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;

/** Deterministic Quick-Add preview parser; it never persists a transaction. */
public final class QuickAddParser {
    private final CategoryStore categories;private final QuickAddKeywordMapping[] mappings;private final Clock clock;
    public QuickAddParser(CategoryStore categories,QuickAddKeywordMapping[] mappings){this(categories,mappings,Clock.system(ZoneId.of("Asia/Kuala_Lumpur")));}
    public QuickAddParser(CategoryStore categories,QuickAddKeywordMapping[] mappings,Clock clock){this.categories=Objects.requireNonNull(categories);this.mappings=Objects.requireNonNull(mappings).clone();this.clock=Objects.requireNonNull(clock);for(int i=0;i<mappings.length;i++){if(categories.findById(mappings[i].categoryId())==null)throw new IllegalArgumentException("Mapping references an unknown category.");for(int j=0;j<i;j++)if(mappings[j].keyword().equalsIgnoreCase(mappings[i].keyword()))throw new IllegalArgumentException("Duplicate quick-add keyword.");}}
    public QuickAddPreview parse(String input){LocalDate date=LocalDate.now(clock);if(input==null||input.isBlank())return ask("Enter a transaction description and amount.",date);
        String lower=input.toLowerCase(java.util.Locale.ROOT);
        if(lower.matches(".*\\b(save|saving|transfer|withdraw|debt payment|repayment)\\b.*"))return ask("This sounds like a savings or debt operation. Use its dedicated screen.",date);
        String amountToken=null;String[] words=input.trim().split("\\s+");int amountIndex=-1;BigDecimal amount=null;
        for(int i=0;i<words.length;i++){String token=words[i].replaceFirst("(?i)^RM","").replace(",","");if(token.matches("\\d+(?:\\.\\d{1,2})?")){if(amount!=null)return ask("More than one amount was found; clarify which amount to use.",date);try{amount=new BigDecimal(token);amountToken=words[i];amountIndex=i;}catch(NumberFormatException ignored){return ask("The amount could not be read.",date);}}}
        if(amount==null||amount.signum()<=0)return ask("Provide one positive amount.",date);
        String categoryId=null;for(QuickAddKeywordMapping mapping:mappings)if(lower.contains(mapping.keyword())){if(categoryId!=null&&!categoryId.equals(mapping.categoryId()))return ask("Several categories match; choose the intended category.",date);categoryId=mapping.categoryId();}
        if(categoryId==null)return ask("No approved category keyword matched; choose a category.",date);
        Category category=categories.findById(categoryId);if(category==null||!category.isActive())return ask("The matched category is unavailable; choose an active category.",date);
        StringBuilder desc=new StringBuilder();for(int i=0;i<words.length;i++){if(i==amountIndex)continue;if(desc.length()>0)desc.append(' ');desc.append(words[i]);}
        if(desc.isEmpty())return ask("Add a description.",date);
        return new QuickAddPreview(true,null,category.getTransactionType(),categoryId,desc.toString(),amount,date);
    }
    private static QuickAddPreview ask(String reason,LocalDate date){return new QuickAddPreview(false,reason,null,null,null,null,date);}
}
