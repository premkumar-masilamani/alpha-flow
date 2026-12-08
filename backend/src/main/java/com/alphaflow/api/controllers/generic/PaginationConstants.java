package com.alphaflow.api.controllers.generic;

import lombok.experimental.UtilityClass;

/** Shared pagination defaults and clamping bounds across all REST API controllers. */
@UtilityClass
public class PaginationConstants {

  public static final String DEFAULT_PAGE_PARAM = "0";
  public static final int DEFAULT_PAGE_SIZE = 250;
  public static final String DEFAULT_PAGE_SIZE_PARAM = "250";
  public static final int MIN_PAGE_SIZE = 1;
  public static final int MAX_PAGE_SIZE = 1000;
}
