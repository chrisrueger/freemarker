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

import java.time.Duration;

/**
 * Builder for {@link LimitingTemplateProcessingGuard}. All limits default to 0, which means that the limit is not
 * enforced. For each property there's a JavaBeans setter (like {@link #setMaxCallDepth(int)}), which is what the
 * <a href="Configurable.html#fm_obe">object builder expression</a> syntax uses, and a fluent method that returns the
 * builder itself (like {@link #maxCallDepth(int)}).
 *
 * @since 2.3.36
 */
public class LimitingTemplateProcessingGuardBuilder {

    private long maxTotalLoopIterations;
    private int maxLoopNestingLevel;
    private long maxTotalBuiltInIterations;
    private int maxCallDepth;
    private long maxTotalCallableInvocations;
    private int maxTemplateInclusionDepth;
    private long maxProcessingTimeMillis;
    private boolean checkThreadInterrupted;
    private int builtInIterationCheckInterval = 1000;

    public LimitingTemplateProcessingGuardBuilder() {
        // Nothing to do
    }

    /**
     * Creates a new {@link LimitingTemplateProcessingGuard} with the current settings of this builder. The builder
     * can be used further after this, as the created object doesn't depend on it.
     */
    public LimitingTemplateProcessingGuard build() {
        return new LimitingTemplateProcessingGuard(this);
    }

    public long getMaxTotalLoopIterations() {
        return maxTotalLoopIterations;
    }

    /**
     * The maximum number of iterations that all {@code #list} (and {@code #items}) loops can do together during the
     * processing of a template. 0 means no limit.
     */
    public void setMaxTotalLoopIterations(long maxTotalLoopIterations) {
        this.maxTotalLoopIterations = checkNonNegative("maxTotalLoopIterations", maxTotalLoopIterations);
    }

    /** Fluent version of {@link #setMaxTotalLoopIterations(long)}. */
    public LimitingTemplateProcessingGuardBuilder maxTotalLoopIterations(long maxTotalLoopIterations) {
        setMaxTotalLoopIterations(maxTotalLoopIterations);
        return this;
    }

    public int getMaxLoopNestingLevel() {
        return maxLoopNestingLevel;
    }

    /**
     * The maximum number of {@code #list} loops that can be nested into each other (also counting the loops in the
     * callers of the current macro or function). For example, with value 2, a loop inside a loop is allowed, but
     * not a loop inside a loop inside a loop. 0 means no limit.
     */
    public void setMaxLoopNestingLevel(int maxLoopNestingLevel) {
        this.maxLoopNestingLevel = checkNonNegative("maxLoopNestingLevel", maxLoopNestingLevel);
    }

    /** Fluent version of {@link #setMaxLoopNestingLevel(int)}. */
    public LimitingTemplateProcessingGuardBuilder maxLoopNestingLevel(int maxLoopNestingLevel) {
        setMaxLoopNestingLevel(maxLoopNestingLevel);
        return this;
    }

    public long getMaxTotalBuiltInIterations() {
        return maxTotalBuiltInIterations;
    }

    /**
     * The maximum number of elements that built-ins (like {@code ?sort}, {@code ?join}, {@code ?filter}) can
     * process together during the processing of a template; see
     * {@link TemplateProcessingGuard#onBuiltInIteration(TemplateProcessingState)}. As that checkpoint is only
     * reached after every {@link #setBuiltInIterationCheckInterval(int) builtInIterationCheckInterval} elements, the
     * limit can be exceeded by at most that much before the processing is aborted. 0 means no limit.
     */
    public void setMaxTotalBuiltInIterations(long maxTotalBuiltInIterations) {
        this.maxTotalBuiltInIterations = checkNonNegative("maxTotalBuiltInIterations", maxTotalBuiltInIterations);
    }

    /** Fluent version of {@link #setMaxTotalBuiltInIterations(long)}. */
    public LimitingTemplateProcessingGuardBuilder maxTotalBuiltInIterations(long maxTotalBuiltInIterations) {
        setMaxTotalBuiltInIterations(maxTotalBuiltInIterations);
        return this;
    }

    public int getMaxCallDepth() {
        return maxCallDepth;
    }

    /**
     * The maximum depth of nested macro and function calls, which is typically reached because of runaway recursion.
     * 0 means no limit. (Without a limit, too deep recursion leads to {@link StackOverflowError}.)
     */
    public void setMaxCallDepth(int maxCallDepth) {
        this.maxCallDepth = checkNonNegative("maxCallDepth", maxCallDepth);
    }

    /** Fluent version of {@link #setMaxCallDepth(int)}. */
    public LimitingTemplateProcessingGuardBuilder maxCallDepth(int maxCallDepth) {
        setMaxCallDepth(maxCallDepth);
        return this;
    }

    public long getMaxTotalCallableInvocations() {
        return maxTotalCallableInvocations;
    }

    /**
     * The maximum number of macro and function calls during the processing of a template. 0 means no limit.
     */
    public void setMaxTotalCallableInvocations(long maxTotalCallableInvocations) {
        this.maxTotalCallableInvocations = checkNonNegative(
                "maxTotalCallableInvocations", maxTotalCallableInvocations);
    }

    /** Fluent version of {@link #setMaxTotalCallableInvocations(long)}. */
    public LimitingTemplateProcessingGuardBuilder maxTotalCallableInvocations(long maxTotalCallableInvocations) {
        setMaxTotalCallableInvocations(maxTotalCallableInvocations);
        return this;
    }

    public int getMaxTemplateInclusionDepth() {
        return maxTemplateInclusionDepth;
    }

    /**
     * The maximum depth of nested template inclusions and imports (like when a template includes itself). 0 means no
     * limit.
     */
    public void setMaxTemplateInclusionDepth(int maxTemplateInclusionDepth) {
        this.maxTemplateInclusionDepth = checkNonNegative("maxTemplateInclusionDepth", maxTemplateInclusionDepth);
    }

    /** Fluent version of {@link #setMaxTemplateInclusionDepth(int)}. */
    public LimitingTemplateProcessingGuardBuilder maxTemplateInclusionDepth(int maxTemplateInclusionDepth) {
        setMaxTemplateInclusionDepth(maxTemplateInclusionDepth);
        return this;
    }

    public long getMaxProcessingTimeMillis() {
        return maxProcessingTimeMillis;
    }

    /**
     * The maximum time (wall-clock time, in milliseconds) that the processing of a template can take. This is checked
     * at every checkpoint (see {@link TemplateProcessingGuard}). 0 means no limit.
     */
    public void setMaxProcessingTimeMillis(long maxProcessingTimeMillis) {
        this.maxProcessingTimeMillis = checkNonNegative("maxProcessingTimeMillis", maxProcessingTimeMillis);
    }

    /** Fluent version of {@link #setMaxProcessingTimeMillis(long)}. */
    public LimitingTemplateProcessingGuardBuilder maxProcessingTimeMillis(long maxProcessingTimeMillis) {
        setMaxProcessingTimeMillis(maxProcessingTimeMillis);
        return this;
    }

    /** Same as {@link #maxProcessingTimeMillis(long)}, but with a {@link Duration} parameter. */
    public LimitingTemplateProcessingGuardBuilder maxProcessingTime(Duration maxProcessingTime) {
        setMaxProcessingTimeMillis(maxProcessingTime.toMillis());
        return this;
    }

    public boolean isCheckThreadInterrupted() {
        return checkThreadInterrupted;
    }

    /**
     * Whether to abort the processing if the "interrupted" flag of the current thread is set (see
     * {@link Thread#interrupt()}). This is checked at every checkpoint (see {@link TemplateProcessingGuard}). This
     * allows another thread (like a watchdog that enforces a timeout) to stop the template processing. The interrupted
     * flag is not cleared. Defaults to {@code false}.
     */
    public void setCheckThreadInterrupted(boolean checkThreadInterrupted) {
        this.checkThreadInterrupted = checkThreadInterrupted;
    }

    /** Fluent version of {@link #setCheckThreadInterrupted(boolean)}. */
    public LimitingTemplateProcessingGuardBuilder checkThreadInterrupted(boolean checkThreadInterrupted) {
        setCheckThreadInterrupted(checkThreadInterrupted);
        return this;
    }

    public int getBuiltInIterationCheckInterval() {
        return builtInIterationCheckInterval;
    }

    /**
     * See {@link TemplateProcessingGuard#getBuiltInIterationCheckInterval()}; must be at least 1. Defaults to 1000.
     */
    public void setBuiltInIterationCheckInterval(int builtInIterationCheckInterval) {
        if (builtInIterationCheckInterval < 1) {
            throw new IllegalArgumentException(
                    "builtInIterationCheckInterval must be at least 1, but was " + builtInIterationCheckInterval);
        }
        this.builtInIterationCheckInterval = builtInIterationCheckInterval;
    }

    /** Fluent version of {@link #setBuiltInIterationCheckInterval(int)}. */
    public LimitingTemplateProcessingGuardBuilder builtInIterationCheckInterval(int builtInIterationCheckInterval) {
        setBuiltInIterationCheckInterval(builtInIterationCheckInterval);
        return this;
    }

    private static long checkNonNegative(String name, long value) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " can't be negative, but was " + value);
        }
        return value;
    }

    private static int checkNonNegative(String name, int value) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " can't be negative, but was " + value);
        }
        return value;
    }

}
