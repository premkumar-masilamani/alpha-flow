package com.alphaflow.api.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.alphaflow.api.services.TickerDataResetService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class TickerResetControllerTest {

  @Test
  void testResetTickerData() {
    TickerDataResetService resetService = mock(TickerDataResetService.class);
    TickerResetController controller = new TickerResetController(resetService);

    ResponseEntity<Void> response = controller.resetTickerData("AAPL");

    assertEquals(HttpStatus.OK, response.getStatusCode());
    verify(resetService).resetTickerData("AAPL");
  }
}
