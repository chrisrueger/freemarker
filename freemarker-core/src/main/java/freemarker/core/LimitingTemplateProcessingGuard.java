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

import java.util.concurrent.TimeUnit;

import freemarker.template.Template;
import freemarker.template.TemplateException;

/**
 * A {@link TemplateProcessingGuard} that aborts the template processing (by throwing
 * {@link TemplateProcessingAbortedException}) when one of the configured limits is exceeded. Create instances with
 * {@link #builder()} (or with {@link LimitingTemplateProcessingGuardBuilder}). All limits are optional; a limit that
 * is 0 (that's the default for all of them) is not enforced.
 *
 * <p>Example:
 * <pre>{@code
 * cfg.setTemplateProcessingGuard(LimitingTemplateProcessingGuard.builder()
 *         .maxTotalLoopIterations(1_000_000)
 *         .maxLoopNestingLevel(5)
 *         .maxCallDepth(100)
 *         .maxProcessingTimeMillis(5_000)
 *         .build());
 * }</pre>
 *
 * <p>Or, when configured with a {@link java.util.Properties} file (see {@link Configurable#setSetting(String,
 * String)}):
 * <pre>{@code
 * template_processing_guard=LimitingTemplateProcessingGuard(maxTotalLoopIterations=1000000, maxLoopNestingLevel=5, \
 *     maxCallDepth=100, maxProcessingTimeMillis=5000)
 * }</pre>
 *
 * <p>The time limit ({@link #getMaxProcessingTimeMillis()}), and the {@link #isCheckThreadInterrupted()} check
 * are done at every checkpoint (see {@link TemplateProcessingGuard}). Note that if the template calls a Java method
 * that runs for a long time, the time limit can only be enforced when that method has returned, and a checkpoint is
 * reached.
 *
 * <p>Instances are immutable, and thus thread-safe. You can subclass this class to add further checks; in that case
 * call the {@code super} method in the overridden methods.
 *
 * @since 2.3.36
 */
public class LimitingTemplateProcessingGuard implements TemplateProcessingGuard {

    private final long maxTotalLoopIterations;
    private final int maxLoopNestingLevel;
    private final long maxTotalBuiltInIterations;
    private final int maxCallDepth;
    private final long maxTotalCallableInvocations;
    private final int maxTemplateInclusionDepth;
    private final long maxProcessingTimeMillis;
    private final long maxProcessingTimeNanos;
    private final boolean checkThreadInterrupted;
    private final int builtInIterationCheckInterval;

    /**
     * Creates a new instance with the settings of the builder; you can also use
     * {@link LimitingTemplateProcessingGuardBuilder#build()} instead.
     */
    public LimitingTemplateProcessingGuard(LimitingTemplateProcessingGuardBuilder builder) {
        this.maxTotalLoopIterations = builder.getMaxTotalLoopIterations();
        this.maxLoopNestingLevel = builder.getMaxLoopNestingLevel();
        this.maxTotalBuiltInIterations = builder.getMaxTotalBuiltInIterations();
        this.maxCallDepth = builder.getMaxCallDepth();
        this.maxTotalCallableInvocations = builder.getMaxTotalCallableInvocations();
        this.maxTemplateInclusionDepth = builder.getMaxTemplateInclusionDepth();
        this.maxProcessingTimeMillis = builder.getMaxProcessingTimeMillis();
        this.maxProcessingTimeNanos = TimeUnit.MILLISECONDS.toNanos(maxProcessingTimeMillis);
        this.checkThreadInterrupted = builder.isCheckThreadInterrupted();
        this.builtInIterationCheckInterval = builder.getBuiltInIterationCheckInterval();
    }

    /**
     * Creates a new builder, where no limits are set yet.
     */
    public static LimitingTemplateProcessingGuardBuilder builder() {
        return new LimitingTemplateProcessingGuardBuilder();
    }

    @Override
    public void onProcessingStart(TemplateProcessingState state) throws TemplateException {
        checkCommonLimits(state);
    }

    @Override
    public void onLoopIteration(TemplateProcessingState state) throws TemplateException {
        if (maxTotalLoopIterations != 0 && state.getTotalLoopIterations() > maxTotalLoopIterations) {
            throw newLimitExceededException(state,
                    "the total number of loop iterations", "maxTotalLoopIterations", maxTotalLoopIterations);
        }
        if (maxLoopNestingLevel != 0 && state.getLoopNestingLevel() > maxLoopNestingLevel) {
            throw newLimitExceededException(state,
                    "the nesting level of loops", "maxLoopNestingLevel", maxLoopNestingLevel);
        }
        checkCommonLimits(state);
    }

    @Override
    public void onCallableEnter(TemplateProcessingState state) throws TemplateException {
        if (maxCallDepth != 0 && state.getCallDepth() > maxCallDepth) {
            throw newLimitExceededException(state,
                    "the depth of nested macro and function calls", "maxCallDepth", maxCallDepth);
        }
        if (maxTotalCallableInvocations != 0 && state.getTotalCallableInvocations() > maxTotalCallableInvocations) {
            throw newLimitExceededException(state,
                    "the total number of macro and function calls", "maxTotalCallableInvocations",
                    maxTotalCallableInvocations);
        }
        checkCommonLimits(state);
    }

    @Override
    public void onTemplateInclusion(TemplateProcessingState state, Template includedTemplate)
            throws TemplateException {
        if (maxTemplateInclusionDepth != 0 && state.getTemplateInclusionDepth() > maxTemplateInclusionDepth) {
            throw newLimitExceededException(state,
                    "the depth of nested template inclusions and imports", "maxTemplateInclusionDepth",
                    maxTemplateInclusionDepth);
        }
        checkCommonLimits(state);
    }

    @Override
    public void onBuiltInIteration(TemplateProcessingState state) throws TemplateException {
        if (maxTotalBuiltInIterations != 0 && state.getTotalBuiltInIterations() > maxTotalBuiltInIterations) {
            throw newLimitExceededException(state,
                    "the total number of elements processed by built-ins", "maxTotalBuiltInIterations",
                    maxTotalBuiltInIterations);
        }
        checkCommonLimits(state);
    }

    @Override
    public int getBuiltInIterationCheckInterval() {
        return builtInIterationCheckInterval;
    }

    /**
     * Checks the limits that are checked at every checkpoint, that is, the processing time limit, and if the thread
     * was interrupted.
     */
    protected void checkCommonLimits(TemplateProcessingState state) throws TemplateException {
        if (maxProcessingTimeNanos != 0 && state.getElapsedNanos() > maxProcessingTimeNanos) {
            throw newLimitExceededException(state,
                    "the processing time", "maxProcessingTimeMillis", maxProcessingTimeMillis);
        }
        // Note that we must not clear the "interrupted" flag of the thread.
        if (checkThreadInterrupted && Thread.currentThread().isInterrupted()) {
            throw new TemplateProcessingAbortedException(
                    "Template processing was aborted, because the thread was interrupted.",
                    state.getEnvironment());
        }
    }

    /**
     * Creates the exception that's thrown when a limit was exceeded. You can override this to customize the message,
     * or to throw a subclass of {@link TemplateProcessingAbortedException}.
     *
     * @param what
     *            Describes the thing that was limited, like {@code "the total number of loop iterations"}.
     * @param limitName
     *            The name of the JavaBean property of this class that specifies the limit, like
     *            {@code "maxTotalLoopIterations"}.
     * @param limitValue
     *            The value of the limit.
     */
    protected TemplateProcessingAbortedException newLimitExceededException(
            TemplateProcessingState state, String what, String limitName, long limitValue) {
        return new TemplateProcessingAbortedException(
                "Template processing was aborted, because " + what + " has exceeded the limit ("
                        + limitName + "=" + limitValue + ").",
                state.getEnvironment());
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setMaxTotalLoopIterations(long)}. */
    public long getMaxTotalLoopIterations() {
        return maxTotalLoopIterations;
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setMaxLoopNestingLevel(int)}. */
    public int getMaxLoopNestingLevel() {
        return maxLoopNestingLevel;
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setMaxTotalBuiltInIterations(long)}. */
    public long getMaxTotalBuiltInIterations() {
        return maxTotalBuiltInIterations;
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setMaxCallDepth(int)}. */
    public int getMaxCallDepth() {
        return maxCallDepth;
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setMaxTotalCallableInvocations(long)}. */
    public long getMaxTotalCallableInvocations() {
        return maxTotalCallableInvocations;
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setMaxTemplateInclusionDepth(int)}. */
    public int getMaxTemplateInclusionDepth() {
        return maxTemplateInclusionDepth;
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setMaxProcessingTimeMillis(long)}. */
    public long getMaxProcessingTimeMillis() {
        return maxProcessingTimeMillis;
    }

    /** See {@link LimitingTemplateProcessingGuardBuilder#setCheckThreadInterrupted(boolean)}. */
    public boolean isCheckThreadInterrupted() {
        return checkThreadInterrupted;
    }

    @Override
    public String toString() {
        return "LimitingTemplateProcessingGuard("
                + "maxTotalLoopIterations=" + maxTotalLoopIterations
                + ", maxLoopNestingLevel=" + maxLoopNestingLevel
                + ", maxTotalBuiltInIterations=" + maxTotalBuiltInIterations
                + ", maxCallDepth=" + maxCallDepth
                + ", maxTotalCallableInvocations=" + maxTotalCallableInvocations
                + ", maxTemplateInclusionDepth=" + maxTemplateInclusionDepth
                + ", maxProcessingTimeMillis=" + maxProcessingTimeMillis
                + ", checkThreadInterrupted=" + checkThreadInterrupted
                + ", builtInIterationCheckInterval=" + builtInIterationCheckInterval
                + ")";
    }

}
