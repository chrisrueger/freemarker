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

import freemarker.template.TemplateException;
import freemarker.template.TemplateModelException;

/**
 * Thrown by a {@link TemplateProcessingGuard} to abort the template processing. Unlike other
 * {@link TemplateException}-s, this one:
 * <ul>
 *   <li>Is not passed to the
 *       {@link Configurable#setTemplateExceptionHandler(freemarker.template.TemplateExceptionHandler)
 *       TemplateExceptionHandler} (so even with {@code TemplateExceptionHandler.IGNORE_HANDLER}, the processing
 *       will be aborted).
 *   <li>Can't be caught in templates with {@code #attempt}/{@code #recover}.
 *   <li>Is "sticky": once it was thrown, it will be thrown again by all later checkpoints, and finally by
 *       {@link Environment#process()} (which is called by
 *       {@link freemarker.template.Template#process(Object, java.io.Writer)}), even if some Java code (like a custom
 *       directive or method) has caught and suppressed it, or has wrapped it into another exception.
 * </ul>
 *
 * <p>This extends {@link TemplateModelException} (and not just {@link TemplateException}) only so that it can be
 * thrown from inside built-ins and other places where only {@link TemplateModelException} is allowed; it's not an
 * error of a {@link freemarker.template.TemplateModel}.
 *
 * <p>You may subclass this to carry application specific information (like which limit was exceeded).
 *
 * @since 2.3.36
 */
public class TemplateProcessingAbortedException extends TemplateModelException {

    /**
     * @param description
     *            The error message, which should say why the processing was aborted. The FTL stack trace (which
     *            shows where the processing was aborted) will be appended to this automatically.
     * @param env
     *            The {@link Environment} that processes the template; see
     *            {@link TemplateProcessingState#getEnvironment()}.
     */
    public TemplateProcessingAbortedException(String description, Environment env) {
        this(description, null, env);
    }

    /**
     * Same as {@link #TemplateProcessingAbortedException(String, Environment)}, but with a cause exception.
     */
    public TemplateProcessingAbortedException(String description, Throwable cause, Environment env) {
        super(cause, env, description, true);
    }

}
