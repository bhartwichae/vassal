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
package VASSAL.touch.gesture.archfixture;

import java.awt.Point;
import java.lang.reflect.Method;

import VASSAL.Info;
import VASSAL.touch.api.TouchPoint;
import VASSAL.touch.platform.fixturea.PlatformFixtures;

/**
 * Classes in the gesture layer for TouchArchitectureRulesCanFailTest: some break a layer rule on purpose.
 * Only that test imports them; the real rules in TouchArchitectureTest skip test classes.
 */
public final class GestureFixtures {

  private GestureFixtures() {
  }

  /** Breaks rule 2: gesture uses java.awt. */
  public static final class UsesAwt {
    public Point point;
  }

  /** Breaks rule 2: gesture uses reflection. */
  public static final class UsesReflection {
    public Method method;
  }

  /** Breaks rule 2: gesture loads a class by name. */
  public static final class LoadsClassByName {
    public Class<?> load() throws ClassNotFoundException {
      return Class.forName("java.awt.Point");
    }
  }

  /** Breaks rules 2 and 6: gesture uses VASSAL code outside VASSAL.touch. */
  public static final class UsesVassal {
    public Info info;
  }

  /** Breaks rule 7: gesture depends on platform. */
  public static final class UsesPlatform {
    public PlatformFixtures platform;
  }

  /** Breaks no rule. */
  public static final class Clean {
    public TouchPoint point;
  }
}
