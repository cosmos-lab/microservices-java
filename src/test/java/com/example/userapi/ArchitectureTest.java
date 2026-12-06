package com.example.userapi;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.beans.factory.annotation.Autowired;

/** Fails the build when someone breaks the layering. */
@AnalyzeClasses(packages = "com.example.userapi", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  public static final ArchRule controllersDoNotTouchRepositories =
      noClasses()
          .that()
          .haveSimpleNameEndingWith("Controller")
          .should()
          .dependOnClassesThat()
          .haveSimpleNameEndingWith("Repository");

  @ArchTest
  public static final ArchRule controllersDoNotExposeEntities =
      noClasses()
          .that()
          .haveSimpleNameEndingWith("Controller")
          .should()
          .dependOnClassesThat()
          .areAnnotatedWith(Entity.class);

  @ArchTest
  public static final ArchRule servicesDoNotDependOnControllers =
      noClasses()
          .that()
          .haveSimpleNameEndingWith("Service")
          .should()
          .dependOnClassesThat()
          .haveSimpleNameEndingWith("Controller");

  @ArchTest
  public static final ArchRule securityPackageIsIndependentOfDomainPackages =
      noClasses()
          .that()
          .resideInAPackage("com.example.userapi.security..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("com.example.userapi.user..", "com.example.userapi.auth..");

  @ArchTest
  public static final ArchRule userPackageDoesNotDependOnAuthPackage =
      noClasses()
          .that()
          .resideInAPackage("com.example.userapi.user..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("com.example.userapi.auth..");

  @ArchTest
  public static final ArchRule noFieldInjection = noFields().should().beAnnotatedWith(Autowired.class);
}
