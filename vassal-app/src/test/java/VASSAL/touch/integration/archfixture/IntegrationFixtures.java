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
package VASSAL.touch.integration.archfixture;

import VASSAL.touch.api.TouchSource;
import VASSAL.touch.platform.fixturea.PlatformFixtures;

/**
 * Classes in the integration layer for TouchArchitectureRulesCanFailTest: some break a layer rule on purpose.
 * Only that test imports them; the real rules in TouchArchitectureTest skip test classes.
 */
public final class IntegrationFixtures {

  private IntegrationFixtures() {
  }

  /** Breaks rule 9: integration names a platform class instead of using ServiceLoader. */
  public static final class UsesPlatform {
    public PlatformFixtures platform;
  }

  /** Breaks no rule: integration sees adapters only as TouchSource. */
  public static final class Clean {
    public TouchSource source;
  }
}
