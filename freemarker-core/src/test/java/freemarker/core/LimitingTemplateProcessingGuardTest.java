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

import static org.hamcrest.Matchers.*;
import static org.junit.Assert.*;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import freemarker.test.TemplateTest;

public class LimitingTemplateProcessingGuardTest extends TemplateTest {

    @Override
    protected Configuration createConfiguration() throws Exception {
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        cfg.setLogTemplateExceptions(false);
        return cfg;
    }

    private void setGuard(LimitingTemplateProcessingGuardBuilder builder) {
        getConfiguration().setTemplateProcessingGuard(builder.build());
    }

    @Test
    public void testNoLimitsByDefault() throws Exception {
        LimitingTemplateProcessingGuard guard = LimitingTemplateProcessingGuard.builder().build();
        assertEquals(0, guard.getMaxTotalLoopIterations());
        assertEquals(0, guard.getMaxLoopNestingLevel());
        assertEquals(0, guard.getMaxTotalBuiltInIterations());
        assertEquals(0, guard.getMaxCallDepth());
        assertEquals(0, guard.getMaxTotalCallableInvocations());
        assertEquals(0, guard.getMaxTemplateInclusionDepth());
        assertEquals(0, guard.getMaxProcessingTimeMillis());
        assertFalse(guard.isCheckThreadInterrupted());
        assertEquals(1000, guard.getBuiltInIterationCheckInterval());

        getConfiguration().setTemplateProcessingGuard(guard);
        assertOutput(""
                + "<#function f n><#return (n > 0)?then(f(n - 1), 0)></#function>"
                + "<#list 1..30 as i><#list 1..30 as j><#list 1..30 as k></#list></#list></#list>"
                + "${(1..5000)?filter(x -> x % 1000 == 0)?map(x -> x?c)?join(',')} ${f(100)}",
                "1000,2000,3000,4000,5000 0");
    }

    @Test
    public void testMaxTotalLoopIterations() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().maxTotalLoopIterations(5));
        assertOutput("<#list 1..5 as i>${i}</#list>", "12345");
        assertOutput("<#list 1..2 as i><#list 1..1 as j>${i}${j}</#list></#list>", "1121");
        assertErrorContains("<#list 1..6 as i>${i}</#list>",
                TemplateProcessingAbortedException.class,
                "aborted", "total number of loop iterations", "maxTotalLoopIterations=5");
        assertErrorContains("<#list 1..3 as i></#list><#list 1..3 as i></#list>",
                TemplateProcessingAbortedException.class, "maxTotalLoopIterations=5");
        assertErrorContains("<#list 1.. as i></#list>",
                TemplateProcessingAbortedException.class, "maxTotalLoopIterations=5");
    }

    @Test
    public void testExampleFromTheIssue() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().maxTotalLoopIterations(100_000));
        assertErrorContains(""
                + "<#list 1..1000 as i>\n"
                + "  <#list 1..1000 as j>\n"
                + "    do something more expensive here\n"
                + "  </#list>\n"
                + "</#list>",
                TemplateProcessingAbortedException.class, "maxTotalLoopIterations=100000");
    }

    @Test
    public void testMaxLoopNestingLevel() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().maxLoopNestingLevel(2));
        assertOutput("<#list 1..2 as i><#list 1..2 as j>${i}${j};</#list></#list>", "11;12;21;22;");
        assertErrorContains("<#list 1..2 as i><#list 1..2 as j><#list 1..2 as k></#list></#list></#list>",
                TemplateProcessingAbortedException.class, "nesting level of loops", "maxLoopNestingLevel=2");
        // Loops in callers count too:
        assertErrorContains(""
                + "<#macro m><#list 1..2 as k></#list></#macro>"
                + "<#list 1..2 as i><#list 1..2 as j><@m /></#list></#list>",
                TemplateProcessingAbortedException.class, "maxLoopNestingLevel=2");
    }

    @Test
    public void testMaxTotalBuiltInIterations() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder()
                .maxTotalBuiltInIterations(100)
                .builtInIterationCheckInterval(10));
        assertOutput("${(1..100)?join('')?length}", "192");
        assertErrorContains("${(1..200)?join('')?length}",
                TemplateProcessingAbortedException.class,
                "total number of elements processed by built-ins", "maxTotalBuiltInIterations=100");
        assertErrorContains("${(1..)?seq_contains(0)?c}",
                TemplateProcessingAbortedException.class, "maxTotalBuiltInIterations=100");
        assertErrorContains("${(1..200)?map(x -> -x)?sort?first}",
                TemplateProcessingAbortedException.class, "maxTotalBuiltInIterations=100");
        // ?reverse is lazy, so it doesn't do any iterations:
        assertOutput("${(1..1000000)?reverse?first?c}", "1000000");
    }

    @Test
    public void testMaxCallDepth() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().maxCallDepth(10));
        String ftl = "<#function f n><#return (n > 0)?then(f(n - 1), 0)></#function>";
        assertOutput(ftl + "${f(9)}", "0");
        assertErrorContains(ftl + "${f(10)}",
                TemplateProcessingAbortedException.class, "depth of nested macro and function calls", "maxCallDepth=10");
        assertErrorContains("<#macro m><@m /></#macro><@m />",
                TemplateProcessingAbortedException.class, "maxCallDepth=10");
    }

    @Test
    public void testMaxTotalCallableInvocations() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().maxTotalCallableInvocations(3));
        assertOutput("<#macro m>m</#macro><@m /><@m /><@m />", "mmm");
        assertErrorContains("<#macro m>m</#macro><@m /><@m /><@m /><@m />",
                TemplateProcessingAbortedException.class,
                "total number of macro and function calls", "maxTotalCallableInvocations=3");
    }

    @Test
    public void testMaxTemplateInclusionDepth() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().maxTemplateInclusionDepth(2));
        addTemplate("inc1.ftl", "1<#include 'inc2.ftl'>");
        addTemplate("inc2.ftl", "2");
        addTemplate("ok.ftl", "<#include 'inc1.ftl'>");
        addTemplate("self.ftl", "<#include 'self.ftl'>");
        assertOutputForNamed("ok.ftl", "12");
        assertErrorContainsForNamed("self.ftl",
                TemplateProcessingAbortedException.class,
                "depth of nested template inclusions and imports", "maxTemplateInclusionDepth=2");
    }

    @Test
    public void testMaxProcessingTime() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().maxProcessingTime(Duration.ofMillis(200)));
        assertOutput("<#list 1..10 as i>${i}</#list>", "12345678910");
        long startTime = System.nanoTime();
        assertErrorContains("<#list 1.. as i></#list>",
                TemplateProcessingAbortedException.class, "processing time", "maxProcessingTimeMillis=200");
        assertErrorContains("${(1..)?filter(x -> x < 0)?first!'none'}",
                TemplateProcessingAbortedException.class, "maxProcessingTimeMillis=200");
        assertThat(System.nanoTime() - startTime, lessThan(Duration.ofSeconds(30).toNanos()));
    }

    @Test
    public void testCheckThreadInterrupted() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().checkThreadInterrupted(true));
        assertOutput("<#list 1..3 as i>${i}</#list>", "123");
        Thread.currentThread().interrupt();
        try {
            assertErrorContains("<#list 1..3 as i>${i}</#list>",
                    TemplateProcessingAbortedException.class, "thread was interrupted");
            // The interrupted flag is not cleared:
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    public void testCheckThreadInterruptedFromWatchdogThread() throws Exception {
        setGuard(LimitingTemplateProcessingGuard.builder().checkThreadInterrupted(true));
        final Thread templateThread = Thread.currentThread();
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                return;
            }
            templateThread.interrupt();
        });
        watchdog.start();
        try {
            assertErrorContains("<#list 1.. as i></#list>",
                    TemplateProcessingAbortedException.class, "thread was interrupted");
        } finally {
            watchdog.join();
            Thread.interrupted();
        }
    }

    @Test
    public void testSetSettingWithObjectBuilderExpression() throws Exception {
        Configuration cfg = getConfiguration();
        cfg.setSetting("template_processing_guard", ""
                + "LimitingTemplateProcessingGuard("
                + "maxTotalLoopIterations=1000000, maxLoopNestingLevel=5, maxTotalBuiltInIterations=2000000, "
                + "maxCallDepth=100, maxTotalCallableInvocations=10000, maxTemplateInclusionDepth=20, "
                + "maxProcessingTimeMillis=5000, checkThreadInterrupted=true, builtInIterationCheckInterval=500)");
        LimitingTemplateProcessingGuard guard = (LimitingTemplateProcessingGuard) cfg.getTemplateProcessingGuard();
        assertEquals(1000000, guard.getMaxTotalLoopIterations());
        assertEquals(5, guard.getMaxLoopNestingLevel());
        assertEquals(2000000, guard.getMaxTotalBuiltInIterations());
        assertEquals(100, guard.getMaxCallDepth());
        assertEquals(10000, guard.getMaxTotalCallableInvocations());
        assertEquals(20, guard.getMaxTemplateInclusionDepth());
        assertEquals(5000, guard.getMaxProcessingTimeMillis());
        assertTrue(guard.isCheckThreadInterrupted());
        assertEquals(500, guard.getBuiltInIterationCheckInterval());

        cfg.setSetting("templateProcessingGuard", "LimitingTemplateProcessingGuard()");
        guard = (LimitingTemplateProcessingGuard) cfg.getTemplateProcessingGuard();
        assertEquals(0, guard.getMaxTotalLoopIterations());

        cfg.setSetting("templateProcessingGuard", "freemarker.core.LimitingTemplateProcessingGuard(maxCallDepth=1)");
        guard = (LimitingTemplateProcessingGuard) cfg.getTemplateProcessingGuard();
        assertEquals(1, guard.getMaxCallDepth());
    }

    @Test
    public void testBuilderValidation() {
        LimitingTemplateProcessingGuardBuilder builder = LimitingTemplateProcessingGuard.builder();
        try {
            builder.maxTotalLoopIterations(-1);
            fail();
        } catch (IllegalArgumentException e) {
            assertThat(e.getMessage(), containsString("maxTotalLoopIterations"));
        }
        try {
            builder.maxCallDepth(-1);
            fail();
        } catch (IllegalArgumentException e) {
            assertThat(e.getMessage(), containsString("maxCallDepth"));
        }
        try {
            builder.builtInIterationCheckInterval(0);
            fail();
        } catch (IllegalArgumentException e) {
            assertThat(e.getMessage(), containsString("builtInIterationCheckInterval"));
        }
    }

    @Test
    public void testBuilderIsReusable() {
        LimitingTemplateProcessingGuardBuilder builder = LimitingTemplateProcessingGuard.builder().maxCallDepth(1);
        LimitingTemplateProcessingGuard guard1 = builder.build();
        builder.setMaxCallDepth(2);
        LimitingTemplateProcessingGuard guard2 = builder.build();
        assertEquals(1, guard1.getMaxCallDepth());
        assertEquals(2, guard2.getMaxCallDepth());
        assertThat(guard2.toString(), containsString("maxCallDepth=2"));
    }

    @Test
    public void testSubclassing() throws Exception {
        final List<String> log = Collections.synchronizedList(new ArrayList<>());
        getConfiguration().setTemplateProcessingGuard(
                new LimitingTemplateProcessingGuard(LimitingTemplateProcessingGuard.builder().maxLoopNestingLevel(1)) {
                    @Override
                    protected TemplateProcessingAbortedException newLimitExceededException(
                            TemplateProcessingState state, String what, String limitName, long limitValue) {
                        log.add(limitName + " at " + state.getTemplate().getName() + ":" + state.getLine());
                        return new TemplateProcessingAbortedException(
                                "Your template is too complex.", state.getEnvironment());
                    }
                });
        assertErrorContains("<#list 1..2 as i>\n<#list 1..2 as j></#list></#list>",
                TemplateProcessingAbortedException.class, "Your template is too complex.");
        assertEquals(Collections.singletonList("maxLoopNestingLevel at adhoc:2"), log);
    }

}
