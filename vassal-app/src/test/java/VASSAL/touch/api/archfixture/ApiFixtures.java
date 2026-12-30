/*
 *
 * Copyright (c) 2026 by The VASSAL Development Team
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Library General Public
 * License (LGPL) as published by the Free Software Foundation.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Library General Public License for more details.
 *
 * You should have received a copy of the GNU Library General Public
 * License along with this library; if not, copies are available
 * at http://www.opensource.org.
 */
package VASSAL.touch.api.archfixture;

import java.awt.Point;
import java.util.List;

import VASSAL.touch.gesture.GestureConfig;

/**
 * Classes in the api layer for TouchArchitectureRulesCanFailTest: some break a layer rule on purpose.
 * Only that test imports them; the real rules in TouchArchitectureTest skip test classes.
 */
public final class ApiFixtures {

  private ApiFixtures() {
  }

  /** Breaks rule 1: api uses java.awt. */
  public static final class UsesAwt {
    public Point point;
  }

  /** Breaks rule 7: api depends on gesture. */
  public static final class UsesGesture {
    public GestureConfig config;
  }

  /** Breaks no rule. */
  public static final class Clean {
    public List<String> names;
  }
}
