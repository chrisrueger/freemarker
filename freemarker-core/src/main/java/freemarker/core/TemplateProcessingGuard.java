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
import freemarker.template.TemplateException;

/**
 * Callback that FreeMarker invokes at well-defined points ("checkpoints") during template processing, so that the
 * application can stop templates that run for too long, or otherwise use too many resources. This is mostly useful
 * when templates are written by untrusted users (like customers of a SaaS application), as then a template might
 * contain an endless loop (like {@code <#list 1.. as i>...</#list>}), deeply nested loops, runaway recursion, or
 * built-ins applied on huge sequences.
 *
 * <p>The guard is set with {@link Configurable#setTemplateProcessingGuard(TemplateProcessingGuard)}. If no guard is
 * set (that's the default), FreeMarker behaves exactly as without this feature, and the overhead is negligible.
 *
 * <p>The checkpoints are:
 * <ul>
 *   <li>{@link #onProcessingStart(TemplateProcessingState)}: Once, when {@link Environment#process()} starts.
 *   <li>{@link #onLoopIteration(TemplateProcessingState)}: Before each iteration of {@code #list} and
 *       {@code #items}.
 *   <li>{@link #onCallableEnter(TemplateProcessingState)}: Before the body of a macro or function is executed.
 *   <li>{@link #onTemplateInclusion(TemplateProcessingState, Template)}: Before an included or imported template is
 *       executed.
 *   <li>{@link #onBuiltInIteration(TemplateProcessingState)}: Periodically inside built-ins that iterate over
 *       sequences internally (in Java, not with FTL loops).
 * </ul>
 *
 * <p>In each callback, the {@link TemplateProcessingState} parameter tells where the processing is, how many loop
 * iterations were done, how deeply loops and calls are nested, how much time has elapsed, etc. Based on that, the
 * guard can abort the processing by throwing {@link TemplateProcessingAbortedException} (or a subclass of it).
 * That exception, unlike other {@link TemplateException}-s, is not passed to the
 * {@link Configurable#setTemplateExceptionHandler(freemarker.template.TemplateExceptionHandler)
 * TemplateExceptionHandler}, can't be caught with {@code #attempt}/{@code #recover}, and it's ensured that it will be
 * thrown by {@link Environment#process()} (and so by {@link Template#process(Object, java.io.Writer)}), even if some
 * Java code (like a custom directive) catches and suppresses it. Other exceptions thrown by the guard are handled like
 * any other exceptions occurring during template processing.
 *
 * <p>All methods have an empty default implementation, so implementations only need to override the ones they care
 * about. For the typical use cases, you can use {@link LimitingTemplateProcessingGuard} instead of writing your own
 * implementation.
 *
 * <p>Implementations must be thread-safe, as the same instance is typically used by multiple threads concurrently
 * (as it's usually set in the {@link freemarker.template.Configuration}). The state of the current template processing
 * is maintained by FreeMarker, and is available via the {@link TemplateProcessingState} parameter. If the guard needs
 * to store additional state for the current template processing, it can use
 * {@link Environment#setCustomState(Object, Object)} (via {@link TemplateProcessingState#getEnvironment()}).
 *
 * <p>Notes:
 * <ul>
 *   <li>The guard is only active during {@link Environment#process()} (which is what
 *       {@link Template#process(Object, java.io.Writer)} calls). The guard is resolved once when processing starts;
 *       changing the setting during processing has no effect until the next {@link Environment#process()}.
 *   <li>The {@link TemplateProcessingState} object passed to the callbacks is reused by FreeMarker, and it's only
 *       valid during the callback; don't store it, or access it from other threads.
 *   <li>Callbacks are invoked very frequently (potentially for each loop iteration), so they should be fast.
 *   <li>This feature limits what templates can do; it doesn't limit what the Java methods called from templates can
 *       do. Also, it doesn't limit memory usage directly, nor the size of the output (use a {@link java.io.Writer}
 *       that counts the written characters for that).
 * </ul>
 *
 * @since 2.3.36
 */
public interface TemplateProcessingGuard {

    /**
     * Called once at the beginning of {@link Environment#process()}, before the auto-imports and auto-includes are
     * processed.
     */
    default void onProcessingStart(TemplateProcessingState state) throws TemplateException {
        // Does nothing by default
    }

    /**
     * Called before each iteration of a {@code #list} (or {@code #items}) loop, that is, before the nested content is
     * executed for the current item. This is also called for the iterations of lists over hashes.
     * {@link TemplateProcessingState#getLoopIterationIndex()} is the 0-based index of the current iteration,
     * {@link TemplateProcessingState#getTotalLoopIterations()} already includes the current iteration, and
     * {@link TemplateProcessingState#getLoopNestingLevel()} is at least 1.
     */
    default void onLoopIteration(TemplateProcessingState state) throws TemplateException {
        // Does nothing by default
    }

    /**
     * Called when a macro or function (things defined with {@code #macro} or {@code #function}) is called, after the
     * arguments were evaluated, but before the body is executed. {@link TemplateProcessingState#getCallDepth()} already
     * includes the current call, and {@link TemplateProcessingState#getCallableName()} returns the name of the called
     * macro or function.
     */
    default void onCallableEnter(TemplateProcessingState state) throws TemplateException {
        // Does nothing by default
    }

    /**
     * Called before an included template ({@code #include}, auto-include) or an imported template ({@code #import},
     * auto-import, initialization of a lazy import) is executed.
     * {@link TemplateProcessingState#getTemplateInclusionDepth()} already includes the current inclusion.
     *
     * @param includedTemplate
     *            The template that's about to be executed. (Note that {@link TemplateProcessingState#getTemplate()}
     *            is the template that contains the {@code #include} or {@code #import}, if that's known.)
     */
    default void onTemplateInclusion(TemplateProcessingState state, Template includedTemplate)
            throws TemplateException {
        // Does nothing by default
    }

    /**
     * Called periodically inside built-ins that internally iterate through the elements of a sequence or collection,
     * like {@code ?sort}, {@code ?sort_by}, {@code ?join}, {@code ?seq_contains}, {@code ?seq_index_of},
     * {@code ?seq_last_index_of}, {@code ?min}, {@code ?max}, {@code ?sequence}, {@code ?filter}, {@code ?map},
     * {@code ?take_while}, and {@code ?drop_while}. (Without this, such built-ins could do a lot of work, or even run
     * infinitely, without reaching any other checkpoints.) To keep the overhead low, it's not called for each
     * element, but after every {@link #getBuiltInIterationCheckInterval()} elements (counted globally, not per
     * built-in call). {@link TemplateProcessingState#getBuiltInName()} returns the name of the built-in that has
     * reached the checkpoint.
     */
    default void onBuiltInIteration(TemplateProcessingState state) throws TemplateException {
        // Does nothing by default
    }

    /**
     * After how many elements processed inside built-ins should {@link #onBuiltInIteration(TemplateProcessingState)}
     * be called. Must be at least 1. This is only called once, when the template processing starts.
     *
     * @return By default, 1000.
     */
    default int getBuiltInIterationCheckInterval() {
        return 1000;
    }

}
