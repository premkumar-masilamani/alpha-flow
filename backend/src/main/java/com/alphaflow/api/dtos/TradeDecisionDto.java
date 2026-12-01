package com.alphaflow.api.dtos;

import com.alphaflow.common.enums.TradeAction;
import java.time.LocalDate;

public record TradeDecisionDto(LocalDate date, TradeAction decision) {}
