/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package freemarker.core;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;

import freemarker.template.Template;
import freemarker.template.TemplateException;
import freemarker.template.TemplateModelException;

/**
 * Tracks the state of a template processing for a {@link TemplateProcessingGuard}, and invokes the guard at the
 * checkpoints. An instance only exists if a {@link TemplateProcessingGuard} was set when the processing has started
 * (see {@link Environment#getGuardedProcessingState()}), so code that calls this must be prepared for that being
 * {@code null}.
 *
 * <p>The {@code enter...}/{@code exit...} methods must be called in pairs (the {@code exit...} from a
 * {@code finally} block), and they don't invoke the guard. The {@code on...} methods invoke the guard.
 */
final class TemplateProcessingStateImpl implements TemplateProcessingState {

    private final Environment env;
    private final TemplateProcessingGuard guard;
    private final int builtInIterationCheckInterval;
    private final long processingStartNanos;

    private CheckpointKind checkpointKind;
    private TemplateObject location;
    private String builtInName;

    private int loopNestingLevel;
    private String[] loopVariableNames = new String[8];
    private int[] loopIterationIndexes = new int[8];
    private long totalLoopIterations;

    private long totalBuiltInIterations;
    private int builtInIterationsSinceLastCheck;

    private int callDepth;
    private long totalCallableInvocations;

    private int templateInclusionDepth;

    TemplateProcessingStateImpl(Environment env, TemplateProcessingGuard guard) {
        this.env = env;
        this.guard = guard;
        int builtInIterationCheckInterval = guard.getBuiltInIterationCheckInterval();
        if (builtInIterationCheckInterval < 1) {
            throw new IllegalArgumentException(
                    guard.getClass().getName() + ".getBuiltInIterationCheckInterval() has returned "
                    + builtInIterationCheckInterval + ", but it must be at least 1.");
        }
        this.builtInIterationCheckInterval = builtInIterationCheckInterval;
        this.processingStartNanos = System.nanoTime();
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Called by FreeMarker internals

    void onProcessingStart() throws TemplateException {
        prepareCallback(CheckpointKind.PROCESSING_START, null, null);
        try {
            guard.onProcessingStart(this);
        } catch (TemplateProcessingAbortedException e) {
            throw env.setProcessingAborted(e);
        }
    }

    void enterLoop(String loopVariableName) {
        if (loopNestingLevel == loopVariableNames.length) {
            int newLength = loopNestingLevel * 2;
            loopVariableNames = Arrays.copyOf(loopVariableNames, newLength);
            loopIterationIndexes = Arrays.copyOf(loopIterationIndexes, newLength);
        }
        loopVariableNames[loopNestingLevel] = loopVariableName;
        loopIterationIndexes[loopNestingLevel] = -1;
        loopNestingLevel++;
    }

    void exitLoop() {
        loopNestingLevel--;
        loopVariableNames[loopNestingLevel] = null;
    }

    /**
     * Must be called between {@link #enterLoop(String)} and {@link #exitLoop()}.
     */
    void onLoopIteration(TemplateObject location, int iterationIndex) throws TemplateException {
        loopIterationIndexes[loopNestingLevel - 1] = iterationIndex;
        totalLoopIterations++;
        prepareCallback(CheckpointKind.LOOP_ITERATION, location, null);
        try {
            guard.onLoopIteration(this);
        } catch (TemplateProcessingAbortedException e) {
            throw env.setProcessingAborted(e);
        }
    }

    void enterCallable() {
        callDepth++;
        totalCallableInvocations++;
    }

    void exitCallable() {
        callDepth--;
    }

    /**
     * Must be called between {@link #enterCallable()} and {@link #exitCallable()}.
     */
    void onCallableEnter(TemplateObject location) throws TemplateException {
        prepareCallback(CheckpointKind.CALLABLE_ENTER, location, null);
        try {
            guard.onCallableEnter(this);
        } catch (TemplateProcessingAbortedException e) {
            throw env.setProcessingAborted(e);
        }
    }

    void enterTemplateInclusion() {
        templateInclusionDepth++;
    }

    void exitTemplateInclusion() {
        templateInclusionDepth--;
    }

    /**
     * Must be called between {@link #enterTemplateInclusion()} and {@link #exitTemplateInclusion()}.
     */
    void onTemplateInclusion(TemplateObject location, Template includedTemplate) throws TemplateException {
        prepareCallback(CheckpointKind.TEMPLATE_INCLUSION, location, null);
        try {
            guard.onTemplateInclusion(this, includedTemplate);
        } catch (TemplateProcessingAbortedException e) {
            throw env.setProcessingAborted(e);
        }
    }

    /**
     * Called by built-ins for each element they process internally. The guard is only invoked after every
     * {@link TemplateProcessingGuard#getBuiltInIterationCheckInterval()} calls.
     */
    void onBuiltInIteration(BuiltIn builtIn) throws TemplateModelException {
        totalBuiltInIterations++;
        if (++builtInIterationsSinceLastCheck < builtInIterationCheckInterval) {
            return;
        }
        builtInIterationsSinceLastCheck = 0;

        prepareCallback(CheckpointKind.BUILT_IN_ITERATION, builtIn, builtIn.key);
        try {
            guard.onBuiltInIteration(this);
        } catch (TemplateProcessingAbortedException e) {
            throw env.setProcessingAborted(e);
        } catch (TemplateModelException e) {
            throw e;
        } catch (TemplateException e) {
            // Built-ins can only throw TemplateModelException; the error handling will unwrap this.
            throw new TemplateModelException(e.getMessage(), true, e);
        }
    }

    private void prepareCallback(CheckpointKind checkpointKind, TemplateObject location, String builtInName)
            throws TemplateProcessingAbortedException {
        env.rethrowIfProcessingAborted();
        this.checkpointKind = checkpointKind;
        this.location = location;
        this.builtInName = builtInName;
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Public API

    @Override
    public Environment getEnvironment() {
        return env;
    }

    @Override
    public CheckpointKind getCheckpointKind() {
        return checkpointKind;
    }

    @Override
    public Template getTemplate() {
        Template template = location != null ? location.getTemplate() : null;
        return template != null ? template : env.getCurrentTemplate();
    }

    @Override
    public int getLine() {
        return location != null ? location.getBeginLine() : 0;
    }

    @Override
    public int getColumn() {
        return location != null ? location.getBeginColumn() : 0;
    }

    @Override
    public String getBuiltInName() {
        return builtInName;
    }

    @Override
    public String getCallableName() {
        Macro.Context macroContext = env.getCurrentMacroContext();
        return macroContext != null ? macroContext.getMacro().getName() : null;
    }

    @Override
    public String getFTLStackTrace() {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        Environment.outputInstructionStack(env.getInstructionStackSnapshot(), false, pw);
        pw.flush();
        return sw.toString();
    }

    @Override
    public int getLoopNestingLevel() {
        return loopNestingLevel;
    }

    @Override
    public String getLoopVariableName() {
        return loopNestingLevel != 0 ? loopVariableNames[loopNestingLevel - 1] : null;
    }

    @Override
    public int getLoopIterationIndex() {
        return loopNestingLevel != 0 ? loopIterationIndexes[loopNestingLevel - 1] : -1;
    }

    @Override
    public long getTotalLoopIterations() {
        return totalLoopIterations;
    }

    @Override
    public long getTotalBuiltInIterations() {
        return totalBuiltInIterations;
    }

    @Override
    public int getCallDepth() {
        return callDepth;
    }

    @Override
    public long getTotalCallableInvocations() {
        return totalCallableInvocations;
    }

    @Override
    public int getTemplateInclusionDepth() {
        return templateInclusionDepth;
    }

    @Override
    public long getProcessingStartNanos() {
        return processingStartNanos;
    }

    @Override
    public long getElapsedNanos() {
        return System.nanoTime() - processingStartNanos;
    }

    @Override
    public String toString() {
        return "TemplateProcessingState("
                + "checkpointKind=" + checkpointKind
                + ", template=" + getTemplate().getName()
                + ", line=" + getLine()
                + ", column=" + getColumn()
                + (builtInName != null ? ", builtInName=" + builtInName : "")
                + ", loopNestingLevel=" + loopNestingLevel
                + ", totalLoopIterations=" + totalLoopIterations
                + ", totalBuiltInIterations=" + totalBuiltInIterations
                + ", callDepth=" + callDepth
                + ", templateInclusionDepth=" + templateInclusionDepth
                + ", elapsedNanos=" + getElapsedNanos()
                + ")";
    }

}
