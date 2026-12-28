package com.stockpulse;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.web.bind.annotation.RestController;

/**
 * Keeps the modular monolith modular: these rules fail the build when a
 * dependency crosses a boundary it must not cross.
 */
@AnalyzeClasses(packages = "com.stockpulse", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule commonDoesNotDependOnFeatureModules = noClasses()
            .that().resideInAPackage("com.stockpulse.common..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("com.stockpulse..controller..", "com.stockpulse..service..",
                    "com.stockpulse..repository..", "com.stockpulse..entity..", "com.stockpulse..dto..");

    @ArchTest
    static final ArchRule controllersDoNotTouchPersistence = noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAnyPackage("..repository..", "..entity..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule restControllersLiveInControllerPackages = classes()
            .that().areAnnotatedWith(RestController.class)
            .should().resideInAPackage("..controller..");

    @ArchTest
    static final ArchRule calculationCoresArePureJava = noClasses()
            .that().resideInAPackage("..core..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("org.springframework..", "jakarta.persistence..", "org.hibernate..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule servicesDoNotDependOnControllers = noClasses()
            .that().resideInAnyPackage("..service..", "..repository..", "..entity..")
            .should().dependOnClassesThat().resideInAPackage("..controller..");
}
