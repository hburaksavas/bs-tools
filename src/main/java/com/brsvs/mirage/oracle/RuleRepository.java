package com.brsvs.mirage.oracle;

import com.brsvs.mirage.core.Rule;
import java.util.List;

@FunctionalInterface
public interface RuleRepository { List<Rule> load(); }
