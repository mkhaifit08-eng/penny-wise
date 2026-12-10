package com.errorocc8.smartstudentbudgettracker.advisor.action;

/** Supplies one production F2 executor bound to the owner's real services. */
public interface F2ExecutorFactory {
    F2ActionExecutorPort create();
}
