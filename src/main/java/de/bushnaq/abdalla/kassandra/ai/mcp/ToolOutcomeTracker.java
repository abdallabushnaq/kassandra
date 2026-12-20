/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *   distributed under the License is distributed on an "AS IS" BASIS,
 *   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *   See the License for the specific language governing permissions and
 *   limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.ai.mcp;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.support.ToolUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Collects tool invocations for one assistant request, including calls running in parallel.
 * Assistant tools declare their effects beside their Spring AI annotations.
 */
class ToolOutcomeTracker {
    enum Kind { READ, WRITE, UNKNOWN }

    enum State { STARTED, RETURNED, THREW }

    record Outcome(String toolName, String input, Kind kind, State state) {
    }

    private final Map<String, Kind> kinds;
    private final List<Outcome>     outcomes = new ArrayList<>();

    ToolOutcomeTracker() {
        this(Map.of());
    }

    ToolOutcomeTracker(Map<String, Kind> kinds) {
        this.kinds = Map.copyOf(kinds);
    }

    static Map<String, Kind> discoverKinds(Object... toolBeans) {
        Map<String, Kind> kinds = new HashMap<>();
        for (Object bean : toolBeans) {
            // Match Spring AI's method discovery, including proxy targets and unsupported functional return types.
            Class<?> type = AopUtils.isAopProxy(bean) ? AopUtils.getTargetClass(bean) : bean.getClass();
            for (Method method : ReflectionUtils.getDeclaredMethods(type)) {
                if (!ReflectionUtils.USER_DECLARED_METHODS.matches(method)
                        || AnnotationUtils.findAnnotation(method, Tool.class) == null
                        || ClassUtils.isAssignable(Function.class, method.getReturnType())
                        || ClassUtils.isAssignable(Supplier.class, method.getReturnType())
                        || ClassUtils.isAssignable(Consumer.class, method.getReturnType())) {
                    continue;
                }
                ToolEffect effect = AnnotationUtils.findAnnotation(method, ToolEffect.class);
                if (effect == null) {
                    throw new IllegalStateException("Missing @ToolEffect on tool method " + method);
                }
                String name = ToolUtils.getToolName(method);
                Kind kind = effect.value() == ToolEffect.Type.READ ? Kind.READ : Kind.WRITE;
                if (kinds.putIfAbsent(name, kind) != null) {
                    throw new IllegalStateException("Duplicate assistant tool name: " + name);
                }
            }
        }
        return Map.copyOf(kinds);
    }

    synchronized int start(String toolName, String input) {
        Kind kind = kinds.getOrDefault(toolName, Kind.UNKNOWN);
        outcomes.add(new Outcome(toolName, input, kind, State.STARTED));
        return outcomes.size() - 1;
    }

    synchronized void finish(int index, boolean returned) {
        Outcome previous = outcomes.get(index);
        outcomes.set(index, new Outcome(previous.toolName(), previous.input(), previous.kind(),
                returned ? State.RETURNED : State.THREW));
    }

    synchronized List<Outcome> snapshot() {
        return List.copyOf(outcomes);
    }
}
