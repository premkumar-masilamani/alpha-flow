package com.alphaflow.api.dtos;

import com.alphaflow.common.enums.TradeAction;

public record TradeRuleVerdictDto(String ruleName, TradeAction action, String condition) {}
