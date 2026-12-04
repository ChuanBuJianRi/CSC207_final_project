package architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** Bytecode checks for the production dependency boundaries documented in docs/architecture.md. */
class ArchitectureTest {
    private static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("entity", "use_case", "interface_adapter", "data_access", "view", "app");

    @Test
    void agentToolAdaptersDependOnUseCaseBoundariesInsteadOfInteractors() {
        noClasses().that().resideInAnyPackage("interface_adapter.agent..",
                        "interface_adapter.notes..", "interface_adapter.todo..")
                .should().dependOnClassesThat().haveSimpleNameEndingWith("Interactor")
                .check(PRODUCTION);
    }

    @Test
    void modelProtocolsDoNotPerformNetworkOrDatabaseIo() {
        noClasses().that().resideInAPackage("data_access.agent..")
                .should().dependOnClassesThat().resideInAnyPackage("java.net..", "java.sql..")
                .check(PRODUCTION);
    }

    @Test
    void agentUseCasesDoNotPerformIo() {
        noClasses().that().resideInAPackage("use_case.agent..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "java.net..", "java.sql..", "java.io..", "java.nio.file..")
                .check(PRODUCTION);
    }

    @Test
    void entitiesDoNotDependOnUseCasesOrFrameworks() {
        classes().that().resideInAPackage("entity..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("entity..", "java..")
                .check(PRODUCTION);
    }

    @Test
    void useCasesDependOnlyOnEntitiesAndJava() {
        classes().that().resideInAPackage("use_case..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("use_case..", "entity..", "java..")
                .check(PRODUCTION);
    }

    @Test
    void adaptersDoNotDependOnConcreteStorageOrSwing() {
        noClasses().that().resideInAPackage("interface_adapter..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "data_access..", "view..", "app..", "javax.swing..", "java.awt..", "java.sql..")
                .check(PRODUCTION);
    }

    @Test
    void storageDoesNotDependOnPresentation() {
        noClasses().that().resideInAPackage("data_access..")
                .should().dependOnClassesThat().resideInAnyPackage("interface_adapter..", "view..", "app..")
                .check(PRODUCTION);
    }

    @Test
    void viewsDoNotUseConcreteStorageOrJdbc() {
        noClasses().that().resideInAPackage("view..")
                .should().dependOnClassesThat().resideInAnyPackage("data_access..", "java.sql..")
                .check(PRODUCTION);
    }
}
