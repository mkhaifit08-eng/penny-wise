package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.BudgetPlannerException;

/**
 * In-memory object storage using a plain Java array with a separate integer
 * counter, per the mandatory WIX1002 restrictions (PROJECT_OVERVIEW §8.2–8.3)
 * and TR-03: dynamic growth allocates a new larger array and copies existing
 * elements with System.arraycopy(). No Java Collections Framework classes
 * are used for storage.
 */
public abstract class ObjectStore<T> {

    private Object[] items = new Object[10];
    private int count = 0;

    @SuppressWarnings("unchecked")
    protected T get(int index) {
        if (index < 0 || index >= count) {
            throw new BudgetPlannerException("Store index out of range: " + index);
        }
        return (T) items[index];
    }

    public int size() {
        return count;
    }

    protected void add(T item) {
        if (item == null) {
            throw new BudgetPlannerException("Cannot store a null item.");
        }
        if (count == items.length) {
            grow();
        }
        items[count++] = item;
    }

    /** Replaces the item at the given index (update-in-place). */
    protected void set(int index, T item) {
        if (index < 0 || index >= count) {
            throw new BudgetPlannerException("Store index out of range: " + index);
        }
        if (item == null) {
            throw new BudgetPlannerException("Cannot store a null item.");
        }
        items[index] = item;
    }

    /** Removes the item at the index, shifting the remainder left. */
    protected void removeAt(int index) {
        if (index < 0 || index >= count) {
            throw new BudgetPlannerException("Store index out of range: " + index);
        }
        int tail = count - index - 1;
        if (tail > 0) {
            System.arraycopy(items, index + 1, items, index, tail);
        }
        items[--count] = null;
    }

    /** TR-03: dynamic growth using System.arraycopy(). */
    private void grow() {
        Object[] bigger = new Object[items.length * 2];
        System.arraycopy(items, 0, bigger, 0, count);
        items = bigger;
    }

    /** Returns an array snapshot of the stored items (safe against mutation). */
    @SuppressWarnings("unchecked")
    public T[] snapshot(T[] sample) {
        T[] copy = (T[]) java.lang.reflect.Array.newInstance(sample.getClass().getComponentType(), count);
        System.arraycopy(items, 0, copy, 0, count);
        return copy;
    }

    /** Returns the live count; used by persistence to rewrite files. */
    public int getCount() {
        return count;
    }

    /** Raw access for the persistence layer's line-by-line rewrite. */
    protected Object raw(int index) {
        return items[index];
    }
}
