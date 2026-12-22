package com.brsvs.mirage.core;

/** Complete editable rule; id/revision are assigned by the management service on create. */
public record RuleDefinition(String name, boolean enabled, Rule rule) { }
