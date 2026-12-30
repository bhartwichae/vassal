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

import java.util.Calendar;
import java.util.Date;
import java.util.ServiceLoader;
import java.util.Timer;
import java.util.TimerTask;

import VASSAL.touch.api.Gesture;
import VASSAL.touch.api.GestureHandler;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;

import static com.tngtech.archunit.base.DescribedPredicate.alwaysTrue;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaCall.Predicates.target;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.type;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Enforces the touch layer rules of docs/touch/DESIGN.md section 2, one field per numbered rule.
 * A failing rule means the change is wrong, not the test; a rule changes only through a new DECISIONS.md entry.
 * Rules about packages that do not exist yet allow an empty subject, so they guard Phases 4 and 5.
 */
@AnalyzeClasses(packages = "VASSAL", importOptions = ImportOption.DoNotIncludeTests.class)
public class TouchArchitectureTest {

  private static final String TOUCH = "VASSAL.touch..";
  private static final String API = "VASSAL.touch.api..";
  private static final String GESTURE = "VASSAL.touch.gesture..";
  private static final String PLATFORM = "VASSAL.touch.platform..";
  private static final String INTEGRATION = "VASSAL.touch.integration..";
  private static final String SEE = "of docs/touch/DESIGN.md section 2, rule ";

  @ArchTest
  static final ArchRule RULE_1_API_USES_ONLY_CORE_JAVA = classes().that().resideInAPackage(API)
    .should().onlyDependOnClassesThat().resideInAnyPackage("java.lang", "java.util", "java.util.function", API)
    .because("api depends on nothing outside java.lang, java.util, java.util.function, " + SEE + "1");

  @ArchTest
  static final ArchRule RULE_2_GESTURE_USES_ONLY_API_AND_CORE_JAVA = CompositeArchRule
    .of(classes().that().resideInAPackage(GESTURE)
      .should().onlyDependOnClassesThat(
        resideInAnyPackage(API, GESTURE, "java.lang", "java.util", "java.util.function")
          // the classes an honest contributor might reach for; other routes are accepted residuals (DECISIONS.md)
          .and(not(belongToAnyOf(System.class, Thread.class, Timer.class, TimerTask.class, Date.class,
            Calendar.class, ServiceLoader.class)))))
    .and(noClasses().that().resideInAPackage(GESTURE)
      .should().callMethodWhere(target(owner(type(Class.class))).and(target(nameMatching("forName|newInstance"))))
      .orShould().callMethodWhere(target(owner(assignableTo(ClassLoader.class))).and(target(name("loadClass")))))
    .because("gesture depends only on api, java.lang, java.util and java.util.function: no java.awt, javax.swing, "
      + "other VASSAL code, JNA, files, network, clock or threads, and no reflection, service loading or loading "
      + "classes by name to get around this, " + SEE + "2");

  @ArchTest
  static final ArchRule RULE_3_PLATFORM_USES_NO_VASSAL_INTERNALS = noClasses().that().resideInAPackage(PLATFORM)
    .should().dependOnClassesThat(resideInAPackage("VASSAL..").and(resideOutsideOfPackages(API, PLATFORM)))
    .because("platform uses no VASSAL code outside VASSAL.touch.api and VASSAL.touch.platform, " + SEE + "3")
    .allowEmptyShould(true);

  @ArchTest
  static final ArchRule RULE_4_PLATFORM_SEES_NO_GESTURES = noClasses().that().resideInAPackage(PLATFORM)
    .should().dependOnClassesThat(resideInAPackage(GESTURE).or(belongToAnyOf(Gesture.class, GestureHandler.class)))
    .because("platform cannot see gesture types, so it cannot contain gesture logic, " + SEE + "4")
    .allowEmptyShould(true);

  @ArchTest
  static final ArchRule RULE_5_PLATFORM_OS_PACKAGES_ARE_INDEPENDENT = slices().matching("VASSAL.touch.platform.(*)..")
    .should().notDependOnEachOther()
    .ignoreDependency(alwaysTrue(), resideInAPackage("VASSAL.touch.platform.awt.."))
    .because("platform.<os> packages do not depend on each other; each may use platform.awt, " + SEE + "5")
    .allowEmptyShould(true);

  @ArchTest
  static final ArchRule RULE_6_ONLY_INTEGRATION_USES_VASSAL_INTERNALS = noClasses()
    .that().resideInAPackage(TOUCH).and().resideOutsideOfPackage(INTEGRATION)
    .should().dependOnClassesThat(resideInAPackage("VASSAL..").and(resideOutsideOfPackage(TOUCH)))
    .because("only integration depends on VASSAL internals, " + SEE + "6");

  @ArchTest
  static final ArchRule RULE_7_NO_UPWARD_DEPENDENCY = CompositeArchRule
    .of(noClasses().that().resideInAPackage(API)
      .should().dependOnClassesThat().resideInAnyPackage(GESTURE, PLATFORM, INTEGRATION))
    .and(noClasses().that().resideInAPackage(GESTURE)
      .should().dependOnClassesThat().resideInAnyPackage(PLATFORM, INTEGRATION))
    .and(noClasses().that().resideOutsideOfPackage(TOUCH)
      .should().dependOnClassesThat(resideInAPackage(TOUCH).and(resideOutsideOfPackage(INTEGRATION))))
    .because("dependencies point downward only, and VASSAL code outside VASSAL.touch reaches touch only through "
      + "integration, " + SEE + "7");

  @ArchTest
  static final ArchRule RULE_8_JNA_ONLY_IN_PLATFORM = noClasses().that().resideOutsideOfPackage(PLATFORM)
    .should().dependOnClassesThat().resideInAPackage("com.sun.jna..")
    .because("native access through JNA is confined to platform adapters, " + SEE + "8");

  @ArchTest
  static final ArchRule RULE_9_INTEGRATION_NAMES_NO_PLATFORM_CLASS = noClasses().that().resideInAPackage(INTEGRATION)
    .should().dependOnClassesThat().resideInAPackage(PLATFORM)
    .because("integration finds adapters only through ServiceLoader<TouchSource>, so a new OS touches nothing else, "
      + SEE + "9")
    .allowEmptyShould(true);
}
