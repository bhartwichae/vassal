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
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.net.URLClassLoader;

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

  /** Breaks rule 2: gesture loads a class by name through a module. */
  public static final class LoadsClassByNameInAModule {
    public Class<?> load() {
      return Class.forName(getClass().getModule(), "java.awt.Point");
    }
  }

  /** Breaks rule 2: gesture creates an object of a class it only has at run time. */
  public static final class CreatesByReflection {
    @SuppressWarnings("deprecation")
    public Object create(Class<?> type) throws ReflectiveOperationException {
      return type.newInstance();
    }
  }

  /** Breaks rule 2: gesture loads a class through a ClassLoader subclass. */
  public static final class LoadsClassThroughASubclass {
    public Class<?> load(URLClassLoader loader) throws ClassNotFoundException {
      return loader.loadClass("java.awt.Point");
    }
  }

  /** Breaks rule 2: gesture uses method handles. */
  public static final class UsesMethodHandles {
    public MethodHandles.Lookup lookup;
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
