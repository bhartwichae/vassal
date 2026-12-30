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
package VASSAL.touch.platform.fixturea;

import VASSAL.Info;
import VASSAL.touch.api.Gesture;
import VASSAL.touch.api.TouchPoint;
import VASSAL.touch.gesture.GestureConfig;
import VASSAL.touch.platform.fixtureb.OtherOsFixture;

/**
 * Classes in a platform adapter package for TouchArchitectureRulesCanFailTest: some break a layer rule on purpose.
 * Only that test imports them; the real rules in TouchArchitectureTest skip test classes.
 */
public final class PlatformFixtures {

  private PlatformFixtures() {
  }

  /** Breaks rule 3: platform uses VASSAL code outside api and platform. */
  public static final class UsesVassal {
    public Info info;
  }

  /** Breaks rule 4: platform sees a gesture type from api. */
  public static final class UsesGestureType {
    public Gesture gesture;
  }

  /** Breaks rule 4: platform uses the gesture package. */
  public static final class UsesGesturePackage {
    public GestureConfig config;
  }

  /** Breaks rule 5: one OS package depends on another. */
  public static final class UsesOtherOs {
    public OtherOsFixture other;
  }

  /** Breaks no rule. */
  public static final class Clean {
    public TouchPoint point;
  }
}
