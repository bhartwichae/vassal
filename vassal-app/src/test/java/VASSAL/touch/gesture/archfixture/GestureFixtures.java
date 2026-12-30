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
import java.net.Socket;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Calendar;
import java.util.Date;
import java.util.ServiceLoader;
import java.util.Timer;
import java.util.TimerTask;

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
    public Class<?> load(Loader loader) throws ClassNotFoundException {
      return loader.loadClass("java.awt.Point");
    }

    /** A loader in java.lang terms only, so the loadClass call is the only thing that breaks rule 2. */
    public static class Loader extends ClassLoader {
    }
  }

  /** Breaks rule 2: gesture uses method handles. */
  public static final class UsesMethodHandles {
    public MethodHandles.Lookup lookup;
  }

  /** Breaks rule 2: gesture reads the clock. */
  public static final class ReadsTheClock {
    public long now() {
      return System.nanoTime();
    }
  }

  /** Breaks rule 2: gesture reads the clock through java.time. */
  public static final class ReadsTheClockThroughJavaTime {
    public Instant now() {
      return Instant.now();
    }
  }

  /** Breaks rule 2: gesture starts a thread. */
  public static final class StartsAThread {
    public void start(Runnable task) {
      new Thread(task).start();
    }
  }

  /** Breaks rule 2: gesture uses files. */
  public static final class UsesFiles {
    public Path path;
  }

  /** Breaks rule 2: gesture uses the network. */
  public static final class UsesTheNetwork {
    public Socket socket;
  }

  /** Breaks rule 2: gesture schedules on a timer thread. */
  public static final class UsesATimer {
    public Timer timer;
  }

  /** Breaks rule 2: gesture schedules a timer task. */
  public static final class UsesATimerTask {
    public TimerTask task;
  }

  /** Breaks rule 2: gesture reads the clock through Date. */
  public static final class UsesDate {
    public Date date;
  }

  /** Breaks rule 2: gesture reads the clock through Calendar. */
  public static final class UsesCalendar {
    public Calendar calendar;
  }

  /** Breaks rule 2: gesture loads services by name, which could reach platform adapters. */
  public static final class UsesServiceLoader {
    public ServiceLoader<Object> loader;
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
