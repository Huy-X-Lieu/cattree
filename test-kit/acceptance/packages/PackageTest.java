package io.github.huyxlieu.cattree;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Guards the direction of the arrows between CatTree's packages.
 * It reads the compiled classes, so it needs no database and runs in about a second.
 */
@Tag("acceptance")
@Tag("packages")
class PackageTest {

    private static final String ROOT = "io.github.huyxlieu.cattree";

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages(ROOT);

    /** Nothing that sales builds on may know about sales. */
    @Test
    void nothingPointsBackAtSales() {
        ArchRule rule = noClasses().that().resideInAnyPackage(ROOT + ".catalog..", ROOT + ".payments..", ROOT + ".accounts..")
                .should().dependOnClassesThat().resideInAPackage(ROOT + ".sales..")
                .because("sales may use catalog, payments and accounts, and never the other way around");
        rule.check(CLASSES);
    }

    /** A payment is about an amount and a token. It has no business with events or people. */
    @Test
    void paymentsStandsAlone() {
        ArchRule rule = noClasses().that().resideInAPackage(ROOT + ".payments..")
                .should().dependOnClassesThat().resideInAnyPackage(ROOT + ".catalog..", ROOT + ".accounts..", ROOT + ".sales..")
                .because("payments is the package that a real provider will replace one day");
        rule.check(CLASSES);
    }

    /** The shared package is at the bottom. */
    @Test
    void commonKnowsNobody() {
        ArchRule rule = noClasses().that().resideInAPackage(ROOT + ".common..")
                .should().dependOnClassesThat().resideInAnyPackage(ROOT + ".catalog..", ROOT + ".accounts..", ROOT + ".payments..", ROOT + ".sales..")
                .because("every package uses common, so an arrow out of it would close a circle");
        rule.check(CLASSES);
    }
}
