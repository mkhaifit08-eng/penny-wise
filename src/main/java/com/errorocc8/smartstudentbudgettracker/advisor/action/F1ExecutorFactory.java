package com.errorocc8.smartstudentbudgettracker.advisor.action;

/** Supplies one production F1 executor bound to the owner's real services. */
public interface F1ExecutorFactory {
    F1ActionExecutorPort create();
}
