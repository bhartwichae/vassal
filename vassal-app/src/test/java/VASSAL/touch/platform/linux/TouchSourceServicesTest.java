/*
 *
 * Copyright (c) 2027 by The VASSAL Development Team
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

package VASSAL.touch.platform.linux;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

import VASSAL.touch.api.TouchSource;

import org.junit.jupiter.api.Test;

/**
 * The services file, which ArchUnit cannot see (DECISIONS.md "Tier 1 listens through the toolkit", item 6).
 */
public class TouchSourceServicesTest {

  /**
   * DESIGN.md §5.1: the source is registered for ServiceLoader, once; probe does not throw (§3). Without a display it is not
   * available (§5.1: XToolkit only); with one the answer depends on the machine and is not checked.
   */
  @Test
  public void linuxEmulatedSourceIsRegistered() {
    final List<TouchSource> found = new ArrayList<>();
    for (final TouchSource s : ServiceLoader.load(TouchSource.class)) {
      if ("linux-emulated".equals(s.id())) {
        found.add(s);
      }
    }
    assertEquals(1, found.size(), "linux-emulated sources on the class path");

    final TouchSource.Availability a = assertDoesNotThrow(() -> found.get(0).probe());
    if (GraphicsEnvironment.isHeadless()) {
      assertFalse(a.available());
    }
  }
}
