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
package VASSAL.touchfixture;

import VASSAL.touch.api.TouchPoint;

/**
 * Classes outside VASSAL.touch for TouchArchitectureRulesCanFailTest (rule 7): one breaks the rule on purpose.
 * Only that test imports them; the real rules in TouchArchitectureTest skip test classes.
 */
public final class OutsideTouchFixtures {

  private OutsideTouchFixtures() {
  }

  /** Breaks rule 7: VASSAL code outside VASSAL.touch uses touch other than through integration. */
  public static final class UsesTouchApi {
    public TouchPoint point;
  }

  /** Breaks no rule. */
  public static final class Clean {
    public String name;
  }
}
