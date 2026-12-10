package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import com.errorocc8.smartstudentbudgettracker.service.AIHelper;
import com.errorocc8.smartstudentbudgettracker.service.AIServiceException;

/**
 * Production {@link AiTransportPort} delegating directly to central {@link AIHelper#ask(String)}.
 */
public final class AIHelperTransportAdapter implements AiTransportPort {

    private final AIHelper aiHelper;

    public AIHelperTransportAdapter() {
        this(new AIHelper());
    }

    public AIHelperTransportAdapter(AIHelper aiHelper) {
        if (aiHelper == null) {
            throw new IllegalArgumentException("aiHelper must not be null.");
        }
        this.aiHelper = aiHelper;
    }

    @Override
    public String ask(String prompt) throws AIServiceException {
        return aiHelper.ask(prompt);
    }
}
