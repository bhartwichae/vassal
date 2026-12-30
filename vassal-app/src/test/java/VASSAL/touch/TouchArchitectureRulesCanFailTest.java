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
package VASSAL.touch;

import VASSAL.touch.api.archfixture.ApiFixtures;
import VASSAL.touch.gesture.archfixture.GestureFixtures;
import VASSAL.touch.platform.fixturea.PlatformFixtures;
import VASSAL.touch.platform.fixtureb.OtherOsFixture;
import VASSAL.touchfixture.OutsideTouchFixtures;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Proves that each rule in {@link TouchArchitectureTest} can fail, so none passes only because it checks nothing.
 * The fixture classes sit in the real layer packages, which also proves the package names in the rules are spelled
 * right. Rule 8 has no fixture: JNA is not on the classpath yet (DECISIONS.md, JNA deferred).
 */
public class TouchArchitectureRulesCanFailTest {

  private static JavaClasses classes(Class<?>... types) {
    return new ClassFileImporter().importClasses(types);
  }

  private static void assertFails(ArchRule rule, Class<?>... types) {
    final JavaClasses imported = classes(types);
    final AssertionError e = assertThrows(AssertionError.class, () -> rule.check(imported), types[0].getName());
    // ArchUnit also throws when a rule checks no classes; that must not count as the violation
    assertFalse(e.getMessage().contains("failed to check any classes"), e.getMessage());
  }

  private static void assertPasses(ArchRule rule, Class<?>... types) {
    final JavaClasses imported = classes(types);
    assertDoesNotThrow(() -> rule.check(imported), types[0].getName());
  }

  @Test
  public void rule1ApiUsesOnlyCoreJava() {
    assertFails(TouchArchitectureTest.RULE_1_API_USES_ONLY_CORE_JAVA, ApiFixtures.UsesAwt.class);
    assertPasses(TouchArchitectureTest.RULE_1_API_USES_ONLY_CORE_JAVA, ApiFixtures.Clean.class);
  }

  @Test
  public void rule2GestureUsesOnlyApiAndCoreJava() {
    final ArchRule rule = TouchArchitectureTest.RULE_2_GESTURE_USES_ONLY_API_AND_CORE_JAVA;
    assertFails(rule, GestureFixtures.UsesAwt.class);
    assertFails(rule, GestureFixtures.UsesReflection.class);
    assertFails(rule, GestureFixtures.LoadsClassByName.class);
    assertFails(rule, GestureFixtures.LoadsClassByNameInAModule.class);
    assertFails(rule, GestureFixtures.CreatesByReflection.class);
    assertFails(rule, GestureFixtures.LoadsClassThroughASubclass.class);
    assertFails(rule, GestureFixtures.UsesMethodHandles.class);
    assertFails(rule, GestureFixtures.UsesVassal.class);
    assertFails(rule, GestureFixtures.ReadsTheClock.class);
    assertFails(rule, GestureFixtures.ReadsTheClockThroughJavaTime.class);
    assertFails(rule, GestureFixtures.StartsAThread.class);
    assertFails(rule, GestureFixtures.StartsAProcess.class);
    assertFails(rule, GestureFixtures.UsesFiles.class);
    assertFails(rule, GestureFixtures.UsesTheNetwork.class);
    assertFails(rule, GestureFixtures.UsesRuntime.class);
    assertFails(rule, GestureFixtures.UsesAProcess.class);
    assertFails(rule, GestureFixtures.UsesAProcessHandle.class);
    assertFails(rule, GestureFixtures.UsesATimer.class);
    assertFails(rule, GestureFixtures.UsesATimerTask.class);
    assertFails(rule, GestureFixtures.UsesDate.class);
    assertFails(rule, GestureFixtures.UsesACalendarSubclass.class);
    assertFails(rule, GestureFixtures.UsesATimeZoneSubclass.class);
    assertFails(rule, GestureFixtures.UsesServiceLoader.class);
    assertFails(rule, GestureFixtures.UsesAResourceBundleSubclass.class);
    assertPasses(rule, GestureFixtures.Clean.class);
  }

  @Test
  public void rule3PlatformUsesNoVassalInternals() {
    assertFails(TouchArchitectureTest.RULE_3_PLATFORM_USES_NO_VASSAL_INTERNALS, PlatformFixtures.UsesVassal.class);
    assertPasses(TouchArchitectureTest.RULE_3_PLATFORM_USES_NO_VASSAL_INTERNALS, PlatformFixtures.Clean.class);
  }

  @Test
  public void rule4PlatformSeesNoGestures() {
    final ArchRule rule = TouchArchitectureTest.RULE_4_PLATFORM_SEES_NO_GESTURES;
    assertFails(rule, PlatformFixtures.UsesGestureType.class);
    assertFails(rule, PlatformFixtures.UsesGesturePackage.class);
    assertPasses(rule, PlatformFixtures.Clean.class);
  }

  @Test
  public void rule5PlatformOsPackagesAreIndependent() {
    final ArchRule rule = TouchArchitectureTest.RULE_5_PLATFORM_OS_PACKAGES_ARE_INDEPENDENT;
    assertFails(rule, PlatformFixtures.UsesOtherOs.class, OtherOsFixture.class);
    assertPasses(rule, PlatformFixtures.Clean.class, OtherOsFixture.class);
  }

  @Test
  public void rule6OnlyIntegrationUsesVassalInternals() {
    assertFails(TouchArchitectureTest.RULE_6_ONLY_INTEGRATION_USES_VASSAL_INTERNALS, GestureFixtures.UsesVassal.class);
    assertPasses(TouchArchitectureTest.RULE_6_ONLY_INTEGRATION_USES_VASSAL_INTERNALS, GestureFixtures.Clean.class);
  }

  @Test
  public void rule7NoUpwardDependency() {
    final ArchRule rule = TouchArchitectureTest.RULE_7_NO_UPWARD_DEPENDENCY;
    // each import has a class in api, in gesture and outside VASSAL.touch, so no part of the rule checks nothing
    final Class<?> api = ApiFixtures.Clean.class;
    final Class<?> gesture = GestureFixtures.Clean.class;
    final Class<?> outside = OutsideTouchFixtures.Clean.class;
    assertFails(rule, ApiFixtures.UsesGesture.class, gesture, outside);
    assertFails(rule, GestureFixtures.UsesPlatform.class, api, outside);
    assertFails(rule, OutsideTouchFixtures.UsesTouchApi.class, api, gesture);
    assertPasses(rule, api, gesture, outside);
  }
}
