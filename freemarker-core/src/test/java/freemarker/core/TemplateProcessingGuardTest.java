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

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import org.junit.Before;
import org.junit.Test;

import com.google.common.collect.ImmutableMap;

import freemarker.cache.ConditionalTemplateConfigurationFactory;
import freemarker.cache.FileNameGlobMatcher;
import freemarker.core.TemplateProcessingState.CheckpointKind;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateDirectiveModel;
import freemarker.template.TemplateException;
import freemarker.template.TemplateExceptionHandler;
import freemarker.test.TemplateTest;

public class TemplateProcessingGuardTest extends TemplateTest {

    private RecordingGuard guard;

    @Before
    public void setup() {
        guard = new RecordingGuard();
        guard.builtInIterationCheckInterval = 1;
        getConfiguration().setTemplateProcessingGuard(guard);
    }

    @Override
    protected Configuration createConfiguration() throws Exception {
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        cfg.setLogTemplateExceptions(false);
        return cfg;
    }

    @Test
    public void testNoGuardByDefault() throws Exception {
        assertNull(new Configuration(Configuration.VERSION_2_3_34).getTemplateProcessingGuard());
        getConfiguration().setTemplateProcessingGuard(null);
        assertOutput("<#list 1..3 as i>${i}</#list>", "123");
        assertTrue(guard.events.isEmpty());
    }

    @Test
    public void testProcessingStart() throws Exception {
        assertOutput("x", "x");
        assertEquals(Collections.singletonList("PROCESSING_START"), guard.events);
        assertEquals(CheckpointKind.PROCESSING_START, guard.lastKind);
    }

    @Test
    public void testLoopIterationsOfSequence() throws Exception {
        assertOutput("<#list ['a', 'b'] as x>${x}</#list>", "ab");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "LOOP_ITERATION 1:1 nesting=1 var=x index=0 totalLoop=1",
                "LOOP_ITERATION 1:1 nesting=1 var=x index=1 totalLoop=2"),
                guard.events);
    }

    @Test
    public void testLoopIterationsOfCollection() throws Exception {
        addToDataModel("coll", Arrays.asList("a", "b").iterator());
        assertOutput("<#list coll as x>${x}</#list>", "ab");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "LOOP_ITERATION 1:1 nesting=1 var=x index=0 totalLoop=1",
                "LOOP_ITERATION 1:1 nesting=1 var=x index=1 totalLoop=2"),
                guard.events);
    }

    @Test
    public void testLoopIterationsOfHash() throws Exception {
        addToDataModel("h", ImmutableMap.of("k1", 1, "k2", 2));
        assertOutput("<#list h as k, v>${k}=${v};</#list>", "k1=1;k2=2;");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "LOOP_ITERATION 1:1 nesting=1 var=k index=0 totalLoop=1",
                "LOOP_ITERATION 1:1 nesting=1 var=k index=1 totalLoop=2"),
                guard.events);
    }

    @Test
    public void testLoopIterationsWithItems() throws Exception {
        assertOutput("<#list 1..2>[<#items as x>${x}</#items>]</#list>", "[12]");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "LOOP_ITERATION 1:1 nesting=1 var=x index=0 totalLoop=1",
                "LOOP_ITERATION 1:1 nesting=1 var=x index=1 totalLoop=2"),
                guard.events);
    }

    @Test
    public void testEmptyListHasNoIterations() throws Exception {
        assertOutput("<#list [] as x>${x}<#else>empty</#list>", "empty");
        assertEquals(Collections.singletonList("PROCESSING_START"), guard.events);
    }

    @Test
    public void testNestedLoops() throws Exception {
        assertOutput(""
                + "<#list 1..2 as i>\n"
                + "<#list 1..2 as j>${i}${j};</#list>"
                + "</#list>",
                "11;12;21;22;");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "LOOP_ITERATION 1:1 nesting=1 var=i index=0 totalLoop=1",
                "LOOP_ITERATION 2:1 nesting=2 var=j index=0 totalLoop=2",
                "LOOP_ITERATION 2:1 nesting=2 var=j index=1 totalLoop=3",
                "LOOP_ITERATION 1:1 nesting=1 var=i index=1 totalLoop=4",
                "LOOP_ITERATION 2:1 nesting=2 var=j index=0 totalLoop=5",
                "LOOP_ITERATION 2:1 nesting=2 var=j index=1 totalLoop=6"),
                guard.events);
    }

    @Test
    public void testLoopStateRestoredAfterNestedLoop() throws Exception {
        guard.recordedKinds = k -> k == CheckpointKind.CALLABLE_ENTER;
        assertOutput(""
                + "<#macro m>m</#macro>"
                + "<#list 5..6 as i><#list 1..3 as j></#list><@m /></#list>"
                + "<@m />",
                "mmm");
        assertEquals(Arrays.asList(
                "CALLABLE_ENTER 1:63 nesting=1 var=i index=0 totalLoop=4 callDepth=1 callable=m totalCalls=1",
                "CALLABLE_ENTER 1:63 nesting=1 var=i index=1 totalLoop=8 callDepth=1 callable=m totalCalls=2",
                "CALLABLE_ENTER 1:77 totalLoop=8 callDepth=1 callable=m totalCalls=3"),
                guard.events);
    }

    @Test
    public void testLoopNestingCountsLoopsOfCallers() throws Exception {
        guard.recordedKinds = k -> k == CheckpointKind.LOOP_ITERATION;
        assertOutput(""
                + "<#macro m><#list 1..1 as inner>${inner}</#list></#macro>"
                + "<#list 1..1 as outer><@m /></#list>",
                "1");
        assertEquals(Arrays.asList(
                "LOOP_ITERATION 1:57 nesting=1 var=outer index=0 totalLoop=1",
                "LOOP_ITERATION 1:11 nesting=2 var=inner index=0 totalLoop=2 callDepth=1 callable=m totalCalls=1"),
                guard.events);
    }

    @Test
    public void testLoopExitedOnBreakAndError() throws Exception {
        guard.recordedKinds = k -> k == CheckpointKind.CALLABLE_ENTER;
        assertOutput(""
                + "<#macro m>m</#macro>"
                + "<#list 1..10 as i><#if i == 2><#break></#if></#list>"
                + "<#attempt><#list 1..10 as i>${noSuchVar}</#list><#recover>r</#attempt>"
                + "<@m />",
                "rm");
        assertEquals(Collections.singletonList("CALLABLE_ENTER 1:143 totalLoop=3 callDepth=1 callable=m totalCalls=1"),
                guard.events);
    }

    @Test
    public void testCallableEnter() throws Exception {
        assertOutput(""
                + "<#macro m x>[<#nested x>]</#macro>"
                + "<#function f x><#return x * 2></#function>"
                + "<@m 1; y>${f(y)}</@m>",
                "[2]");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "CALLABLE_ENTER 1:77 callDepth=1 callable=m totalCalls=1",
                "CALLABLE_ENTER 1:88 callDepth=2 callable=f totalCalls=2"),
                guard.events);
    }

    @Test
    public void testCallableNameInNestedContent() throws Exception {
        guard.recordedKinds = k -> k == CheckpointKind.LOOP_ITERATION;
        assertOutput(""
                + "<#macro outer><@inner><#list 1..1 as i>${i}</#list></@inner></#macro>"
                + "<#macro inner><#nested></#macro>"
                + "<@outer />",
                "1");
        // The loop is inside the macro "outer" (in the nested content of the "inner" call), but we are 2 calls deep:
        assertEquals(Collections.singletonList(
                "LOOP_ITERATION 1:23 nesting=1 var=i index=0 totalLoop=1 callDepth=2 callable=outer totalCalls=2"),
                guard.events);
    }

    @Test
    public void testRecursion() throws Exception {
        guard.recordedKinds = k -> k == CheckpointKind.CALLABLE_ENTER;
        assertOutput(""
                + "<#function fact n><#return (n <= 1)?then(1, n * fact(n - 1))></#function>"
                + "${fact(3)}",
                "6");
        assertEquals(Arrays.asList(
                "CALLABLE_ENTER 1:76 callDepth=1 callable=fact totalCalls=1",
                "CALLABLE_ENTER 1:49 callDepth=2 callable=fact totalCalls=2",
                "CALLABLE_ENTER 1:49 callDepth=3 callable=fact totalCalls=3"),
                guard.events);
    }

    @Test
    public void testTemplateInclusion() throws Exception {
        addTemplate("inc.ftl", "<#list 1..1 as i>${i}</#list>");
        addTemplate("lib.ftl", "<#macro m>m</#macro>");
        addTemplate("main.ftl", "<#include 'inc.ftl'><#import 'lib.ftl' as lib><@lib.m />");
        assertOutputForNamed("main.ftl", "1m");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "TEMPLATE_INCLUSION main.ftl 1:1 inclusionDepth=1 included=inc.ftl",
                "LOOP_ITERATION inc.ftl 1:1 nesting=1 var=i index=0 totalLoop=1 inclusionDepth=1",
                "TEMPLATE_INCLUSION main.ftl 1:21 totalLoop=1 inclusionDepth=1 included=lib.ftl",
                "CALLABLE_ENTER main.ftl 1:47 totalLoop=1 callDepth=1 callable=m totalCalls=1"),
                guard.eventsWithTemplateName);
    }

    @Test
    public void testNestedAndLazyTemplateInclusion() throws Exception {
        getConfiguration().setLazyImports(true);
        guard.recordedKinds = k -> k == CheckpointKind.TEMPLATE_INCLUSION;
        addTemplate("inc2.ftl", "<#import 'lib.ftl' as lib>${lib.x}");
        addTemplate("inc1.ftl", "<#include 'inc2.ftl'>");
        addTemplate("lib.ftl", "<#assign x = 1>");
        addTemplate("main.ftl", "<#include 'inc1.ftl'>");
        assertOutputForNamed("main.ftl", "1");
        assertEquals(Arrays.asList(
                "TEMPLATE_INCLUSION main.ftl 1:1 inclusionDepth=1 included=inc1.ftl",
                "TEMPLATE_INCLUSION inc1.ftl 1:1 inclusionDepth=2 included=inc2.ftl",
                // Lazy import, so it's executed when lib.x is read:
                "TEMPLATE_INCLUSION inc2.ftl 1:27 inclusionDepth=3 included=lib.ftl"),
                guard.eventsWithTemplateName);
    }

    @Test
    public void testAutoInclude() throws Exception {
        addTemplate("auto.ftl", "a");
        getConfiguration().addAutoInclude("auto.ftl");
        assertOutput("m", "am");
        assertEquals(Arrays.asList(
                "PROCESSING_START",
                "TEMPLATE_INCLUSION 0:0 inclusionDepth=1 included=auto.ftl"),
                guard.events);
    }

    @Test
    public void testBuiltInIterations() throws Exception {
        guard.recordedKinds = k -> k == CheckpointKind.BUILT_IN_ITERATION;
        addToDataModel("coll", new SequenceAsCollection(Arrays.asList(3, 1, 2)));
        String[][] cases = new String[][] {
                { "seq?sort?join(',')", "1,2,3", "sort", "join" },
                // ?map is lazy here, so ?join reaches its checkpoint first:
                { "users?sort_by('n')?map(u -> u.n)?join(',')", "a,b", "sort_by", "join", "map" },
                { "seq?seq_contains(9)?c", "false", "seq_contains" },
                { "coll?seq_contains(9)?c", "false", "seq_contains" },
                { "seq?seq_index_of(9)", "-1", "seq_index_of" },
                { "seq?seq_last_index_of(9)", "-1", "seq_last_index_of" },
                { "coll?seq_index_of(9)", "-1", "seq_index_of" },
                { "seq?min", "1", "min" },
                { "coll?max", "3", "max" },
                { "seq?filter(x -> x > 1)?size", "2", "filter" },
                { "seq?take_while(x -> true)?size", "3", "take_while" },
                { "seq?drop_while(x -> x == 3)?size", "2", "drop_while" },
        };
        for (String[] c : cases) {
            guard.events.clear();
            String ftl = "<#assign seq = [3, 1, 2]><#assign users = [{'n': 'b'}, {'n': 'a'}]>${" + c[0] + "}";
            assertOutput(ftl, c[1]);
            List<String> builtInNames = new ArrayList<>();
            for (String event : guard.events) {
                String builtInName = event.substring(event.indexOf("builtIn=") + 8);
                if (!builtInNames.contains(builtInName)) {
                    builtInNames.add(builtInName);
                }
            }
            assertEquals(c[0], Arrays.asList(c).subList(2, c.length), builtInNames);
        }

        // ?sequence is only eager if its result is stored:
        guard.events.clear();
        assertOutput("<#assign s = coll?sequence>${s?size}", "3");
        assertEquals(3, guard.events.size());
        assertThat(guard.events.get(0), endsWith("builtIn=sequence"));
    }

    @Test
    public void testBuiltInIterationsLazy() throws Exception {
        guard.recordedKinds = k -> k == CheckpointKind.BUILT_IN_ITERATION;
        // ?filter is lazy here, so the iteration is driven by the #list. The #list fetches the 1st element, and then
        // checks if there's a next one, before the 1st iteration starts, hence index -1.
        assertOutput("<#list [1, 2, 3, 4]?filter(x -> x != 2) as x>${x}</#list>", "134");
        assertEquals(Arrays.asList(
                "BUILT_IN_ITERATION 1:8 nesting=1 var=x index=-1 totalBuiltIn=1 builtIn=filter",
                "BUILT_IN_ITERATION 1:8 nesting=1 var=x index=-1 totalBuiltIn=2 builtIn=filter",
                "BUILT_IN_ITERATION 1:8 nesting=1 var=x index=-1 totalBuiltIn=3 builtIn=filter",
                "BUILT_IN_ITERATION 1:8 nesting=1 var=x index=0 totalLoop=1 totalBuiltIn=4 builtIn=filter"),
                guard.events);
    }

    @Test
    public void testBuiltInIterationCheckInterval() throws Exception {
        guard.builtInIterationCheckInterval = 3;
        guard.recordedKinds = k -> k == CheckpointKind.BUILT_IN_ITERATION;
        assertOutput("${(1..10)?join(',')}", "1,2,3,4,5,6,7,8,9,10");
        assertEquals(Arrays.asList(
                "BUILT_IN_ITERATION 1:3 totalBuiltIn=3 builtIn=join",
                "BUILT_IN_ITERATION 1:3 totalBuiltIn=6 builtIn=join",
                "BUILT_IN_ITERATION 1:3 totalBuiltIn=9 builtIn=join"),
                guard.events);
    }

    @Test
    public void testInvalidBuiltInIterationCheckInterval() throws Exception {
        guard.builtInIterationCheckInterval = 0;
        try {
            getOutput("x");
            fail();
        } catch (IllegalArgumentException e) {
            assertThat(e.getMessage(), containsString("getBuiltInIterationCheckInterval"));
        }
    }

    @Test
    public void testEndlessLoopsCanBeAborted() throws Exception {
        guard.abortAfterCheckpoints = 1000;
        for (String ftl : new String[] {
                "<#list 1.. as i></#list>",
                "<#list 1.. as i><#list 1.. as j></#list></#list>",
                "<#list (1..)?filter(x -> x > 0) as i></#list>",
                "<#list (1..)?map(x -> x) as i></#list>",
                "${(1..)?filter(x -> x < 0)?first!'none'}",
                "${(1..)?seq_contains(-1)?c}",
                "${(1..)?seq_index_of(-1)}",
                "<#function f><#return f()></#function>${f()}",
                "<#macro m><@m /></#macro><@m />",
        }) {
            guard.events.clear();
            assertErrorContains(ftl, TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
        }
    }

    @Test
    public void testRecursiveIncludeCanBeAborted() throws Exception {
        guard.abortAfterCheckpoints = 100;
        addTemplate("self.ftl", "<#include 'self.ftl'>");
        assertErrorContainsForNamed("self.ftl", TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
    }

    @Test
    public void testAbortedExceptionHasFtlStackTrace() throws Exception {
        guard.abortAfterCheckpoints = 3;
        Throwable e = assertErrorContains(""
                        + "<#macro m>\n"
                        + "  <#list 1..10 as i></#list>\n"
                        + "</#macro>\n"
                        + "<@m />",
                TemplateProcessingAbortedException.class,
                "Aborted by RecordingGuard");
        assertThat(e.getMessage(), allOf(
                containsString("#list"), containsString("line 2"), containsString("@m"), containsString("line 4")));
        assertThat(guard.lastFtlStackTrace, allOf(containsString("#list"), containsString("@m")));
        assertEquals(e, guard.lastThrown);
    }

    @Test
    public void testAbortBypassesTemplateExceptionHandler() throws Exception {
        getConfiguration().setTemplateExceptionHandler(TemplateExceptionHandler.IGNORE_HANDLER);
        // Sanity check: Other errors are ignored
        assertOutput("a${noSuchVar}b", "ab");

        guard.abortAfterCheckpoints = 3;
        assertErrorContains("<#list 1..10 as i>${i}</#list>",
                TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
    }

    @Test
    public void testAbortCanNotBeCaughtByAttempt() throws Exception {
        guard.abortAfterCheckpoints = 3;
        assertErrorContains(
                "<#attempt><#list 1..10 as i>${i}</#list><#recover>recovered</#attempt>",
                TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
        assertErrorContains(
                "<#attempt><#attempt><#list 1..10 as i>${i}</#list><#recover>r1</#attempt><#recover>r2</#attempt>",
                TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
    }

    @Test
    public void testAbortIsStickyIfSuppressedByJavaCode() throws Exception {
        addToDataModel("suppress", (TemplateDirectiveModel) (env, params, loopVars, body) -> {
            try {
                body.render(env.getOut());
            } catch (TemplateException e) {
                // Suppressed
            }
        });
        guard.abortAfterCheckpoints = 3;

        // The next checkpoint rethrows it:
        assertErrorContains(
                "<@suppress><#list 1..10 as i>${i}</#list></@suppress><#list 1..10 as i>${i}</#list>",
                TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
        // The guard wasn't invoked anymore after the abort:
        assertEquals(3, guard.events.size());

        // Even if there are no more checkpoints, Environment.process() throws it:
        guard.events.clear();
        assertErrorContains(
                "<@suppress><#list 1..10 as i>${i}</#list></@suppress>after",
                TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
    }

    @Test
    public void testAbortIsUnwrappedIfWrappedByJavaCode() throws Exception {
        addToDataModel("wrapRte", (TemplateDirectiveModel) (env, params, loopVars, body) -> {
            try {
                body.render(env.getOut());
            } catch (TemplateException e) {
                throw new IllegalStateException("Wrapper", e);
            }
        });
        addToDataModel("wrapTe", (TemplateDirectiveModel) (env, params, loopVars, body) -> {
            try {
                body.render(env.getOut());
            } catch (TemplateException e) {
                throw new _MiscTemplateException(e, env, "Wrapper");
            }
        });
        guard.abortAfterCheckpoints = 3;

        for (String directive : new String[] { "wrapRte", "wrapTe" }) {
            for (boolean inAttempt : new boolean[] { false, true }) {
                guard.events.clear();
                String ftl = "<@" + directive + "><#list 1..10 as i>${i}</#list></@>";
                if (inAttempt) {
                    ftl = "<#attempt>" + ftl + "<#recover>recovered</#attempt>";
                }
                Throwable e = assertErrorContains(ftl,
                        TemplateProcessingAbortedException.class, "Aborted by RecordingGuard");
                assertSame(guard.lastThrown, e);
            }
        }
    }

    @Test
    public void testOtherExceptionsOfGuardAreHandledNormally() throws Exception {
        getConfiguration().setTemplateExceptionHandler(TemplateExceptionHandler.IGNORE_HANDLER);
        guard.throwOtherExceptionOnLoopIteration = true;
        // The IGNORE_HANDLER makes the #list to be skipped:
        assertOutput("a<#list 1..10 as i>${i}</#list>b", "ab");

        getConfiguration().setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        assertOutput("<#attempt><#list 1..10 as i>${i}</#list><#recover>r</#attempt>", "r");
    }

    @Test
    public void testOtherExceptionsOfGuardInBuiltIns() throws Exception {
        guard.throwOtherExceptionOnBuiltInIteration = true;
        assertErrorContains("${[1, 2]?join(',')}", "Other exception from guard");
        assertErrorContains("${[1, 2]?map(x -> x)?join(',')}", "Other exception from guard");
        assertOutput("<#attempt>${[1, 2]?join(',')}<#recover>r</#attempt>", "r");
    }

    @Test
    public void testSettingCanNotBeChangedFromTemplate() throws Exception {
        assertErrorContains("<#setting template_processing_guard='null'>",
                "changing this setting from inside a template isn't supported");
        assertErrorContains("<#setting templateProcessingGuard='null'>",
                "changing this setting from inside a template isn't supported");
    }

    @Test
    public void testSettingInheritance() throws Exception {
        Configuration cfg = getConfiguration();
        Template t = new Template(null, "<#list 1..2 as i>${i}</#list>", cfg);
        assertFalse(t.isTemplateProcessingGuardSet());
        assertSame(guard, t.getTemplateProcessingGuard());

        // Set on Template level:
        RecordingGuard templateGuard = new RecordingGuard();
        t.setTemplateProcessingGuard(templateGuard);
        assertTrue(t.isTemplateProcessingGuardSet());
        assertOutput(t, "12");
        assertTrue(guard.events.isEmpty());
        assertEquals(3, templateGuard.events.size());

        // Set to null on Environment level:
        templateGuard.events.clear();
        Environment env = t.createProcessingEnvironment(null, new StringWriter());
        assertSame(templateGuard, env.getTemplateProcessingGuard());
        env.setTemplateProcessingGuard(null);
        assertTrue(env.isTemplateProcessingGuardSet());
        assertNull(env.getTemplateProcessingGuard());
        env.process();
        assertTrue(templateGuard.events.isEmpty());
        assertTrue(guard.events.isEmpty());
    }

    @Test
    public void testGuardIsResolvedWhenProcessingStarts() throws Exception {
        Template t = new Template(null, "<#list 1..2 as i>${i}${changeGuard()}</#list>", getConfiguration());
        Environment env = t.createProcessingEnvironment(
                ImmutableMap.of("changeGuard", (freemarker.template.TemplateMethodModelEx) args -> {
                    Environment.getCurrentEnvironment().setTemplateProcessingGuard(null);
                    return "";
                }),
                new StringWriter());
        env.process();
        assertEquals(3, guard.events.size());
    }

    @Test
    public void testSetSetting() throws Exception {
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setSetting(Configurable.TEMPLATE_PROCESSING_GUARD_KEY_SNAKE_CASE,
                RecordingGuard.class.getName() + "()");
        assertThat(cfg.getTemplateProcessingGuard(), instanceOf(RecordingGuard.class));
        cfg.setSetting(Configurable.TEMPLATE_PROCESSING_GUARD_KEY_CAMEL_CASE, "null");
        assertNull(cfg.getTemplateProcessingGuard());
        assertTrue(cfg.isTemplateProcessingGuardSet());
        assertTrue(cfg.getSettingNames(false).contains(Configurable.TEMPLATE_PROCESSING_GUARD_KEY_SNAKE_CASE));
        assertTrue(cfg.getSettingNames(true).contains(Configurable.TEMPLATE_PROCESSING_GUARD_KEY_CAMEL_CASE));
    }

    @Test
    public void testTemplateConfiguration() throws Exception {
        Configuration cfg = getConfiguration();
        TemplateConfiguration tc = new TemplateConfiguration();
        RecordingGuard tcGuard = new RecordingGuard();
        tc.setTemplateProcessingGuard(tcGuard);
        cfg.setTemplateConfigurations(new ConditionalTemplateConfigurationFactory(
                new FileNameGlobMatcher("*.guarded"), tc));
        addTemplate("t.guarded", "<#list 1..2 as i>${i}</#list>");
        addTemplate("t.ftl", "<#list 1..2 as i>${i}</#list>");
        assertOutputForNamed("t.guarded", "12");
        assertEquals(3, tcGuard.events.size());
        assertTrue(guard.events.isEmpty());
        assertOutputForNamed("t.ftl", "12");
        assertEquals(3, guard.events.size());
    }

    /**
     * Records the checkpoints, and can abort after a given number of them.
     */
    public static class RecordingGuard implements TemplateProcessingGuard {
        final List<String> events = new ArrayList<>();
        final List<String> eventsWithTemplateName = new ArrayList<>();
        Predicate<CheckpointKind> recordedKinds = k -> true;
        int abortAfterCheckpoints;
        int builtInIterationCheckInterval = 1000;
        boolean throwOtherExceptionOnLoopIteration;
        boolean throwOtherExceptionOnBuiltInIteration;
        CheckpointKind lastKind;
        String lastFtlStackTrace;
        TemplateProcessingAbortedException lastThrown;
        private int checkpointCount;

        @Override
        public void onProcessingStart(TemplateProcessingState state) throws TemplateException {
            onCheckpoint(state, null);
        }

        @Override
        public void onLoopIteration(TemplateProcessingState state) throws TemplateException {
            if (throwOtherExceptionOnLoopIteration) {
                throw new _MiscTemplateException(state.getEnvironment(), "Other exception from guard");
            }
            onCheckpoint(state, null);
        }

        @Override
        public void onCallableEnter(TemplateProcessingState state) throws TemplateException {
            onCheckpoint(state, null);
        }

        @Override
        public void onTemplateInclusion(TemplateProcessingState state, Template includedTemplate)
                throws TemplateException {
            onCheckpoint(state, includedTemplate);
        }

        @Override
        public void onBuiltInIteration(TemplateProcessingState state) throws TemplateException {
            if (throwOtherExceptionOnBuiltInIteration) {
                throw new _MiscTemplateException(state.getEnvironment(), "Other exception from guard");
            }
            onCheckpoint(state, null);
        }

        @Override
        public int getBuiltInIterationCheckInterval() {
            return builtInIterationCheckInterval;
        }

        private void onCheckpoint(TemplateProcessingState state, Template includedTemplate)
                throws TemplateProcessingAbortedException {
            lastKind = state.getCheckpointKind();
            if (recordedKinds.test(state.getCheckpointKind())) {
                events.add(describe(state, includedTemplate, false));
                eventsWithTemplateName.add(describe(state, includedTemplate, true));
            }
            checkpointCount++;
            if (abortAfterCheckpoints != 0 && checkpointCount >= abortAfterCheckpoints) {
                lastFtlStackTrace = state.getFTLStackTrace();
                lastThrown = new TemplateProcessingAbortedException(
                        "Aborted by RecordingGuard after " + checkpointCount + " checkpoints",
                        state.getEnvironment());
                throw lastThrown;
            }
        }

        private static String describe(
                TemplateProcessingState state, Template includedTemplate, boolean withTemplateName) {
            CheckpointKind kind = state.getCheckpointKind();
            StringBuilder sb = new StringBuilder(kind.name());
            if (kind == CheckpointKind.PROCESSING_START) {
                return sb.toString();
            }
            if (withTemplateName) {
                sb.append(' ').append(state.getTemplate().getName());
            }
            sb.append(' ').append(state.getLine()).append(':').append(state.getColumn());
            if (state.getLoopNestingLevel() != 0) {
                sb.append(" nesting=").append(state.getLoopNestingLevel())
                        .append(" var=").append(state.getLoopVariableName())
                        .append(" index=").append(state.getLoopIterationIndex());
            } else {
                assertNull(state.getLoopVariableName());
                assertEquals(-1, state.getLoopIterationIndex());
            }
            if (state.getTotalLoopIterations() != 0) {
                sb.append(" totalLoop=").append(state.getTotalLoopIterations());
            }
            if (state.getTotalBuiltInIterations() != 0) {
                sb.append(" totalBuiltIn=").append(state.getTotalBuiltInIterations());
            }
            if (state.getCallDepth() != 0) {
                sb.append(" callDepth=").append(state.getCallDepth());
            }
            if (state.getCallableName() != null) {
                sb.append(" callable=").append(state.getCallableName());
            }
            if (state.getTotalCallableInvocations() != 0) {
                sb.append(" totalCalls=").append(state.getTotalCallableInvocations());
            }
            if (state.getTemplateInclusionDepth() != 0) {
                sb.append(" inclusionDepth=").append(state.getTemplateInclusionDepth());
            }
            if (includedTemplate != null) {
                sb.append(" included=").append(includedTemplate.getName());
            }
            if (state.getBuiltInName() != null) {
                assertEquals(CheckpointKind.BUILT_IN_ITERATION, kind);
                sb.append(" builtIn=").append(state.getBuiltInName());
            } else {
                assertNotEquals(CheckpointKind.BUILT_IN_ITERATION, kind);
            }
            assertTrue(state.getElapsedNanos() >= 0);
            return sb.toString();
        }
    }

    /**
     * Exposes a list as {@link freemarker.template.TemplateCollectionModel} only (not as sequence), to test the
     * collection code paths of the built-ins.
     */
    public static class SequenceAsCollection implements freemarker.template.TemplateCollectionModel {
        private final List<?> list;

        SequenceAsCollection(List<?> list) {
            this.list = list;
        }

        @Override
        public freemarker.template.TemplateModelIterator iterator() {
            final java.util.Iterator<?> it = list.iterator();
            return new freemarker.template.TemplateModelIterator() {
                @Override
                public freemarker.template.TemplateModel next() throws freemarker.template.TemplateModelException {
                    return new freemarker.template.SimpleNumber((Number) it.next());
                }

                @Override
                public boolean hasNext() {
                    return it.hasNext();
                }
            };
        }
    }

}
