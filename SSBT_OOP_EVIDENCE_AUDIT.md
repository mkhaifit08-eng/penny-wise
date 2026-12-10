# SSBT OOP Implementation Evidence Audit

**Date:** 2026-12-10
**Method:** Independent inspection of the current Java source under `src/main/java/com/errorocc8/smartstudentbudgettracker/`. No files were modified; only read-only Git checks were used.

---

## 1. Executive Summary

| Claim | Feature 1 (Category) | Feature 2 (FinancialRecord) |
|---|---|---|
| Abstract superclass | **VERIFIED** | **VERIFIED** |
| Declared subclasses extend it | **VERIFIED** (2 subclasses) | **VERIFIED** (3 subclasses) |
| Method overriding | **VERIFIED** — 2 abstract methods overridden in each subclass | **VERIFIED** — 2 abstract methods implemented in each subclass |
| Superclass-typed storage of subclass objects | **VERIFIED** — `Category[]` arrays hold both subclasses | **PARTIAL** — no `FinancialRecord[]` array exists |
| Runtime polymorphism / dynamic dispatch | **VERIFIED** — `isStandard()`/`isActive()` called through `Category` references | **VERIFIED but weaker** — dispatch through `FinancialRecord` parameters; undermined by an `instanceof` chain in the same code path |

**Bottom line:** Feature 1 provides the strongest, cleanest demonstration of all three OOP concepts and is the recommended slide example. Feature 2 genuinely overrides abstract methods and does dispatch through superclass references, but its polymorphic call sites also contain an `instanceof`-based type check (`ChangeGroup.entityTypeOf`) that a WIX1002 examiner could flag as *avoiding* polymorphism, and one subclass returns a structural zero from `getAmount()`. Do not present Feature 2 as the primary polymorphism example.

---

## 2. Verified Inheritance Hierarchies

### 2.1 Feature 1 — Category

**`Category` — abstract class. Confirmed.**
`src/main/java/com/errorocc8/smartstudentbudgettracker/model/Category.java:6`

```java
public abstract class Category {
    private final String id;
    private final String name;
    private final TransactionType transactionType;
    ...
    public abstract boolean isStandard();   // line 35
    public abstract boolean isActive();     // line 37
}
```

**Subclasses — both extend `Category`. Confirmed.**

`model/StandardCategory.java:4`
```java
public final class StandardCategory extends Category {
    public StandardCategory(String id, String name, TransactionType transactionType) {
        super(id, name, transactionType);
    }
```

`model/CustomCategory.java:4`
```java
public final class CustomCategory extends Category {
    private final boolean active;
    public CustomCategory(String id, String name, TransactionType transactionType, boolean active) {
        super(id, name, transactionType);
        this.active = active;
    }
```

Both constructors invoke `super(...)` — genuine constructor chaining up to the abstract parent.

### 2.2 Feature 2 — FinancialRecord

**`FinancialRecord` — abstract class. Confirmed.**
`src/main/java/com/errorocc8/smartstudentbudgettracker/budgetplanner/model/FinancialRecord.java:18`

```java
public abstract class FinancialRecord {
    private final String id;
    private final LocalDateTime createdAt;
    ...
    public abstract BigDecimal getAmount();  // line 50
    public abstract String describe();       // line 53
}
```

**All three proposed subclasses extend it. Confirmed.**

| Subclass | Declaration |
|---|---|
| `BudgetCategory` | `budgetplanner/model/BudgetCategory.java:11` — `public class BudgetCategory extends FinancialRecord` |
| `CategoryBudget` | `budgetplanner/model/CategoryBudget.java:12` — `public class CategoryBudget extends FinancialRecord` |
| `IncomeAllocation` | `budgetplanner/model/IncomeAllocation.java:13` — `public class IncomeAllocation extends FinancialRecord` |

(Note: unlike the F1 subclasses, these are concrete, not `final`, classes — immaterial for the slide.)

---

## 3. Verified Overridden Methods

### 3.1 Feature 1

| Method | `StandardCategory` | `CustomCategory` |
|---|---|---|
| `isStandard()` | returns `true` (StandardCategory.java:9–12) | returns `false` (CustomCategory.java:12–15) |
| `isActive()` | returns `true` (StandardCategory.java:14–17) | returns the `active` field (CustomCategory.java:17–20) |

```java
// StandardCategory.java
@Override
public boolean isStandard() { return true; }

@Override
public boolean isActive()   { return true; }

// CustomCategory.java
@Override
public boolean isStandard() { return false; }

@Override
public boolean isActive()   { return active; }
```

Both use explicit `@Override` annotations. Same signatures, different behaviour — a textbook override pair.

### 3.2 Feature 2

| Method | `BudgetCategory` | `CategoryBudget` | `IncomeAllocation` |
|---|---|---|---|
| `getAmount()` | returns `BigDecimal.ZERO.setScale(2)` (BudgetCategory.java:76–82) — categories hold no money; structural value | returns `plannedAmount` (CategoryBudget.java:77–80) | returns `actual` (IncomeAllocation.java:114–117) |
| `describe()` | `"Parent"/"Child category '<name>'"` (BudgetCategory.java:84–88) | `"Budget <plannedAmount> for category ... in period ..."` (CategoryBudget.java:82–86) | `"<type> allocation for category ... (target ..., actual ...)"` (IncomeAllocation.java:119–123) |

All six implementations carry `@Override`. **Caution for the slide:** `BudgetCategory.getAmount()` returning zero is semantically correct (commented at BudgetCategory.java:77–80) but is a weak pedagogical example of "different behaviour per subclass" — the interesting variation in F2 is in `describe()`.

---

## 4. Runtime Polymorphism Evidence

### 4.1 Feature 1 — STRONG, fully verified

**Superclass-typed storage holding subclass objects. Confirmed.**

`store/CategoryStore.java:15–16`
```java
private Category[] incomeCategories  = new Category[INITIAL_CAPACITY];
private Category[] expenseCategories = new Category[INITIAL_CAPACITY];
```
Both arrays are declared as the abstract type `Category[]` and, at runtime, hold a mix of `StandardCategory` and `CustomCategory` objects (standard categories are seeded by `CategoryService`; custom categories are added by the user).

**Dynamic dispatch through the superclass reference. Confirmed at multiple call sites:**

1. `store/CategoryStore.java:48–53` — `getCustomCategories()` iterates `Category[]` and calls the *overridden* `isStandard()` through the base-type reference; the subclass implementation decides the result:
```java
for (Category category : incomeCategories) {
    if (category != null && !category.isStandard()) result[next++] = category;
}
```
2. `store/CategoryStore.java:103,120` — `setCustomCategoryActive`/related guards call `category.isStandard()` on base-type references.
3. `store/CategoryStore.java:171` — `copyCategories(...)` filters with `source[index].isActive()` through the base type.
4. **Cross-package dispatch:** `service/QuickAddParser.java:25`
```java
Category category = categories.findById(categoryId);
if (category == null || !category.isActive()) return ask(...);
```
`findById` (`CategoryStore.java:33–36`) returns a `Category` reference that may point to either subclass; `category.isActive()` dispatches to `StandardCategory.isActive()` or `CustomCategory.isActive()` depending on the runtime object. This is dynamic method dispatch in production code, outside the model package — the strongest single snippet available.

### 4.2 Feature 2 — VERIFIED but with caveats

**Superclass-typed parameter receiving subclass objects. Confirmed.**

`budgetplanner/service/BudgetPlannerService.java:112–115`
```java
private void record(ChangeGroup g, BudgetRevision.ChangeType type,
                    FinancialRecord rec, String previous, String current) {
    g.add(revisions, newId("revision_counter", "F2REV"), type, rec, previous, current);
}
```
Call sites pass concrete subclass objects, e.g. `record(g, CREATE, cb, null, cb.describe())` (BudgetPlannerService.java:332, also :188, :206, :372, :458, :525–527, :557–559). Inside `ChangeGroup.add` (:168–173), `rec.getId()` is called through the `FinancialRecord` reference, and the `describe()` calls at :525/:527/:557/:559 are invoked on variables typed as the concrete class but reached via the same revision-recording path.

**However, two caveats prevent calling F2's polymorphism "clean":**

1. **`instanceof` type-checking instead of dispatch.** `BudgetPlannerService.java:166–178`:
```java
private static String entityTypeOf(FinancialRecord rec) {
    if (rec instanceof CategoryBudget)   { return "CategoryBudget"; }
    if (rec instanceof IncomeAllocation) { return "IncomeAllocation"; }
    if (rec instanceof BudgetCategory)   { return "BudgetCategory"; }
    return rec.getClass().getSimpleName();
}
```
This explicitly inspects runtime types rather than letting dynamic dispatch do the work. An examiner may point out that a polymorphic `entityType()` method on `FinancialRecord` would be the idiomatic design. It is still correct Java, but it weakens a "we use polymorphism everywhere" claim.
2. **No superclass-typed collection.** There is no `FinancialRecord[]` anywhere; each subclass has its own dedicated store (`CategoryBudgetStore`, `IncomeAllocationStore`, etc.). The polymorphism is parameter-based only, not array/collection-based like F1's `Category[]`.
3. `BudgetCategory.getAmount()` returns a structural zero — true per design (comment at BudgetCategory.java:77–80) but not a compelling "different behaviour" demo.

**Verdict:** F2 *does* demonstrate runtime polymorphism through `FinancialRecord` parameters and dispatched `describe()`/`getId()` calls, but it is a secondary example. Presenting F2 as the flagship polymorphism proof would invite scrutiny of the `instanceof` chain.

---

## 5. Evidence Table (summary)

| Item | F1 evidence | F2 evidence |
|---|---|---|
| Class declaration | `Category.java:6` `public abstract class Category` | `FinancialRecord.java:18` `public abstract class FinancialRecord` |
| Inheritance | `StandardCategory.java:4`, `CustomCategory.java:4` — `extends Category` | `BudgetCategory.java:11`, `CategoryBudget.java:12`, `IncomeAllocation.java:13` — `extends FinancialRecord` |
| Overriding | `@Override isStandard()/isActive()` in both subclasses | `@Override getAmount()/describe()` in all three subclasses |
| Base-type reference | `CategoryStore.java:15–16` `Category[]` arrays; `QuickAddParser.java:25` `Category category = ...` | `BudgetPlannerService.java:113,154,168` `FinancialRecord rec` parameters |
| Dynamic dispatch | `category.isStandard()` / `category.isActive()` on `Category` references (CategoryStore.java:49,52,103,120,171; QuickAddParser.java:25) | `rec.getId()` via `FinancialRecord` (BudgetPlannerService.java:169); `cb.describe()`/`a.describe()` dispatched through the revision path (:332,:525,:557) |

---

## 6. Inaccurate / Unsupported Claims to Avoid in the Presentation

1. **Do not claim F2 stores subclass objects in a `FinancialRecord[]` array.** No such array exists; each subclass has its own store. F2 polymorphism is parameter-based only.
2. **Do not claim "the codebase always uses polymorphism instead of type checks."** `ChangeGroup.entityTypeOf` (BudgetPlannerService.java:166–178) uses an `instanceof` chain on the same objects it receives polymorphically.
3. **Do not present `BudgetCategory.getAmount()` as an example of meaningful behavioural variation** — it deliberately returns zero (structural, documented in-source).
4. **Do not claim `StandardCategory`/`CustomCategory` are the only subclasses of `Category`** without qualification — they are the only two *in the current source*, which is fine, but the abstract getters `getId/getName/getTransactionType` are `final` (Category.java:23–33), not overridden.
5. F2 subclasses are concrete classes, not `final`; F1 subclasses are `final`. Minor, but keep descriptions accurate if the slide mentions it.

---

## 7. Recommended Slide Content

**Recommended example: Feature 1 — the Category hierarchy.**

Suggested slide bullets (all directly supported by source):

- **Inheritance:** `StandardCategory` and `CustomCategory` `extends` the abstract class `Category`, reusing shared identity fields (`id`, `name`, `transactionType`) and constructor chaining via `super(...)`.
- **Abstract methods:** `Category` declares `isStandard()` and `isActive()` without bodies; every concrete subclass *must* implement them.
- **Method overriding:** same method, different behaviour — Standard always `true/true`; Custom returns `false` / its `active` flag.
- **Runtime polymorphism:** `CategoryStore` keeps one `Category[]` array per transaction type holding *both* subclass objects. Code such as `if (!category.isStandard())` and `category.isActive()` runs the *subclass's* version at runtime, decided by the JVM, not the reference type.
- **One-line demo snippet for the slide:**
```java
Category[] categories = ...;              // holds StandardCategory AND CustomCategory
for (Category c : categories)
    if (!c.isStandard()) ...              // dynamic dispatch: CustomCategory.isStandard() runs
```

Optional secondary mention (one line): Feature 2's `FinancialRecord` applies the same pattern with three subclasses overriding `getAmount()`/`describe()`.

---

## 8. Presenter Explanation (5–7 minute video script)

> "For our OOP implementation, the clearest example is the Category hierarchy in Feature 1.
>
> [Inheritance] At the top we have an abstract class, `Category`. It's declared `abstract`, which means we can never create a plain `Category` object — it exists only to be inherited from. It holds the fields every category shares: an ID, a name, and a transaction type. Below it, two classes extend it: `StandardCategory`, the built-in categories like Food or Transport, and `CustomCategory`, which the student creates themselves. Both subclasses call `super(...)` first, so the parent constructor does the shared validation and field setup.
>
> [Overriding] `Category` declares two abstract methods: `isStandard()` and `isActive()`. Because they're abstract, each subclass is *forced* to provide its own version. `StandardCategory` always returns true — a standard category is, by definition, standard and always active and cannot be deleted. `CustomCategory` returns false for `isStandard()`, and for `isActive()` it returns its own `active` field, because a custom category can be switched off without deleting it. Same method signature, different behaviour — that's method overriding, and we annotate both with `@Override` so the compiler checks we really are overriding.
>
> [Runtime polymorphism] Now the key part: how is this actually used? The `CategoryStore` class stores categories in arrays declared as the *parent type*: `Category[]`. At runtime, those arrays hold a mixture of `StandardCategory` and `CustomCategory` objects — the array doesn't care which. Then code like `if (!category.isStandard())` or `category.isActive()` is written against the parent type only. When it runs, the JVM looks at the *actual object* and calls that subclass's version of the method. A standard category and a custom category give different answers from the exact same line of code. That's runtime polymorphism: the behaviour is decided while the program is running, through dynamic method dispatch.
>
> [Why it matters] The benefit is extensibility: if we ever add a third kind of category, the store and the parsing code don't change at all — the new subclass just provides its own `isStandard()` and `isActive()`.
>
> [Optional closing] The same pattern appears in Feature 2, where `BudgetCategory`, `CategoryBudget`, and `IncomeAllocation` all extend an abstract `FinancialRecord` and override `getAmount()` and `describe()`. But our strongest, cleanest demonstration is Feature 1, because the polymorphic dispatch happens through superclass-typed arrays in real production code."

---

*All snippets above were copied from the current source files cited. Verified implementation only; theoretical framing is confined to §7–§8 and marked as presentation narrative.*
