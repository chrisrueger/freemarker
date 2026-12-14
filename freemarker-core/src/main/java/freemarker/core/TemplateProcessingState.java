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

import freemarker.template.Template;

/**
 * The state of the current template processing, as seen by a {@link TemplateProcessingGuard}. FreeMarker creates
 * one instance per {@link Environment#process()} call (only if a {@link TemplateProcessingGuard} is set), and reuses
 * it for all callbacks. Thus, the values returned by the methods are only valid during the callback (except for
 * {@link #getEnvironment()} and {@link #getProcessingStartNanos()}), and the object should not be stored, nor used
 * from other threads. Users are not supposed to implement this interface.
 *
 * <p>All counters ("total" values) are for the current {@link Environment#process()} call, and they start from 0.
 *
 * @since 2.3.36
 */
public interface TemplateProcessingState {

    /**
     * The kind of the checkpoint where the {@link TemplateProcessingGuard} was invoked. Each value corresponds to one
     * method of {@link TemplateProcessingGuard}.
     *
     * @since 2.3.36
     */
    enum CheckpointKind {
        /** See {@link TemplateProcessingGuard#onProcessingStart(TemplateProcessingState)} */
        PROCESSING_START,
        /** See {@link TemplateProcessingGuard#onLoopIteration(TemplateProcessingState)} */
        LOOP_ITERATION,
        /** See {@link TemplateProcessingGuard#onCallableEnter(TemplateProcessingState)} */
        CALLABLE_ENTER,
        /** See {@link TemplateProcessingGuard#onTemplateInclusion(TemplateProcessingState, Template)} */
        TEMPLATE_INCLUSION,
        /** See {@link TemplateProcessingGuard#onBuiltInIteration(TemplateProcessingState)} */
        BUILT_IN_ITERATION
    }

    /**
     * The {@link Environment} that processes the template. Not {@code null}.
     */
    Environment getEnvironment();

    /**
     * The kind of checkpoint we are at. Not {@code null}.
     */
    CheckpointKind getCheckpointKind();

    /**
     * The template that contains the template language construct (like the {@code #list}, the macro call, the
     * built-in) that has reached the checkpoint. If that's not known (like for
     * {@link CheckpointKind#PROCESSING_START}), then it's the current template
     * ({@link Environment#getCurrentTemplate()}). Not {@code null}.
     */
    Template getTemplate();

    /**
     * The 1-based line number in {@link #getTemplate()} of the template language construct that has reached the
     * checkpoint, or 0 if that's not known.
     */
    int getLine();

    /**
     * The 1-based column number in {@link #getTemplate()} of the template language construct that has reached the
     * checkpoint, or 0 if that's not known.
     */
    int getColumn();

    /**
     * The name of the built-in (without the {@code ?}, like {@code "sort_by"}) for
     * {@link CheckpointKind#BUILT_IN_ITERATION}, otherwise {@code null}.
     */
    String getBuiltInName();

    /**
     * The name of the innermost macro or function whose code is being executed (for
     * {@link CheckpointKind#CALLABLE_ENTER} that's the macro or function being called), or {@code null} if we aren't
     * inside a macro or function. Note that inside the nested content of a macro call (what {@code #nested} calls),
     * this is the name of the macro or function that contains the macro call, as that's where that code was written.
     */
    String getCallableName();

    /**
     * The FTL stack trace at the checkpoint, in the same format as in error messages. As calculating this is
     * relatively expensive, only call this when it's really needed (like when you have decided to abort the
     * processing, or for logging).
     */
    String getFTLStackTrace();

    /**
     * How many {@code #list} loops are currently being executed (including loops in the callers of the current macro
     * or function). 0 if we aren't inside any loop. For {@link CheckpointKind#LOOP_ITERATION}, this includes the loop
     * whose iteration is about to start.
     */
    int getLoopNestingLevel();

    /**
     * The name of the (first) loop variable of the innermost loop that's currently being executed, or {@code null} if
     * we aren't inside a loop.
     */
    String getLoopVariableName();

    /**
     * The 0-based index of the current iteration in the innermost loop that's currently being executed, or -1 if we
     * aren't inside a loop, or if the innermost loop hasn't started its first iteration yet (like when the elements
     * of a lazily generated sequence are being calculated before the first iteration).
     */
    int getLoopIterationIndex();

    /**
     * The number of iterations done by all loops since the processing has started, including the current iteration.
     */
    long getTotalLoopIterations();

    /**
     * The number of elements processed inside built-ins since the processing has started; see
     * {@link TemplateProcessingGuard#onBuiltInIteration(TemplateProcessingState)}.
     */
    long getTotalBuiltInIterations();

    /**
     * How many macro and function calls are nested into each other at this point (0 if we aren't inside a macro or
     * function). For {@link CheckpointKind#CALLABLE_ENTER}, this includes the call that's being entered.
     */
    int getCallDepth();

    /**
     * The number of macro and function calls since the processing has started.
     */
    long getTotalCallableInvocations();

    /**
     * How many template inclusions or imports are nested into each other at this point (0 if we are in the main
     * template). For {@link CheckpointKind#TEMPLATE_INCLUSION}, this includes the inclusion that's being started.
     */
    int getTemplateInclusionDepth();

    /**
     * The {@link System#nanoTime()} when the processing has started.
     */
    long getProcessingStartNanos();

    /**
     * Nanoseconds elapsed since the processing has started (based on {@link System#nanoTime()}).
     */
    long getElapsedNanos();

}
