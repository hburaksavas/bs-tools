package com.brsvs.mirage.bean;

import com.brsvs.mirage.core.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.autoproxy.AbstractAutoProxyCreator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.ResolvableType;
import java.util.*;

public final class MockBeanPostProcessor extends AbstractAutoProxyCreator {
    private final Set<String> beanNames;
    private final ObjectProvider<MockEngine> engine;
    private final ObjectProvider<ObjectMapper> mapper;
    public MockBeanPostProcessor(Set<String> beanNames, ObjectProvider<MockEngine> engine, ObjectProvider<ObjectMapper> mapper) {
        this.beanNames = Set.copyOf(beanNames); this.engine = engine; this.mapper = mapper;
        setProxyTargetClass(true);
    }
    @Override protected Object[] getAdvicesAndAdvisorsForBean(Class<?> beanClass, String beanName, org.springframework.aop.TargetSource source) {
        if (!beanNames.contains(beanName)) return DO_NOT_PROXY;
        if (beanClass.getName().startsWith("com.brsvs.mirage.")) throw new IllegalArgumentException("Cannot mock Mirage infrastructure");
        return new Object[]{(MethodInterceptor) call -> {
            if (call.getMethod().getDeclaringClass() == Object.class) return call.proceed();
            ObjectMapper json = mapper.getObject();
            ObjectNode input = json.createObjectNode();
            input.set("arguments", json.valueToTree(call.getArguments()));
            input.set("parameterTypes", json.valueToTree(Arrays.stream(call.getMethod().getParameterTypes()).map(Class::getName).toList()));
            MockResult result = engine.getObject().execute(new Invocation(Invocation.TargetType.BEAN, beanName,
                call.getMethod().getName(), null, input, Map.of()));
            if (!result.mocked()) return call.proceed();
            if (call.getMethod().getReturnType() == void.class) return null;
            if (result.body().isNull() && call.getMethod().getReturnType().isPrimitive()) throw new IllegalArgumentException("Null mock for primitive return");
            var type = ResolvableType.forMethodReturnType(call.getMethod(), beanClass).getType();
            return json.convertValue(result.body(), json.getTypeFactory().constructType(type));
        }};
    }
}
