package ua.nure.neurorobot;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The structure rules of docs/architecture.md, sections (a) and (b), as executable checks. Every feature leans on
 * them: a rule that is not tested is not a rule.
 */
class ArchitectureTest {

    private static final String ROOT = "ua.nure.neurorobot";

    /** Table a.1: module to the modules it may depend on. */
    private static final Map<String, List<String>> ALLOWED = new LinkedHashMap<>();

    static {
        ALLOWED.put("infra", List.of());
        ALLOWED.put("events", List.of("infra"));
        ALLOWED.put("worlds", List.of("infra"));
        ALLOWED.put("ai", List.of("worlds"));
        ALLOWED.put("simulation", List.of("worlds", "ai"));
        ALLOWED.put("auth", List.of("infra", "events"));
        ALLOWED.put("realtime", List.of("infra", "events", "auth"));
        ALLOWED.put("sessions", List.of("infra", "events", "auth", "realtime", "worlds"));
        ALLOWED.put("participants", List.of("infra", "events", "auth", "realtime", "worlds", "sessions"));
        ALLOWED.put("models", List.of("infra", "events", "auth", "realtime", "worlds", "ai", "sessions", "participants"));
        ALLOWED.put("wallet", List.of("infra", "events", "auth", "realtime", "worlds", "sessions", "participants", "models"));
        ALLOWED.put("scores", List.of("infra", "events", "auth", "realtime", "sessions", "participants"));
        ALLOWED.put("training",
                List.of("infra", "events", "auth", "realtime", "worlds", "ai", "sessions", "participants", "models", "wallet"));
        ALLOWED.put("attempts", List.of("infra", "events", "auth", "realtime", "worlds", "ai", "simulation", "sessions",
                "participants", "models", "wallet", "scores"));
        ALLOWED.put("sync", List.of("infra", "worlds", "auth", "sessions", "participants", "models", "wallet", "scores",
                "training", "attempts"));
    }

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(ROOT);
    }

    private static String module(String name) {
        return ROOT + "." + name + "..";
    }

    @Test
    void everyModuleOfTheTableExists() {
        for (String module : ALLOWED.keySet()) {
            classes().that().resideInAPackage(module(module)).should().bePublic().orShould().notBePublic()
                    .because("module " + module + " of architecture section (a) must have classes")
                    .check(classes);
        }
    }

    @Test
    void modulesRespectTheDependencyTable() {
        for (Map.Entry<String, List<String>> entry : ALLOWED.entrySet()) {
            String module = entry.getKey();
            List<String> forbidden = new ArrayList<>();
            for (String other : ALLOWED.keySet()) {
                if (!other.equals(module) && !entry.getValue().contains(other)) {
                    forbidden.add(module(other));
                }
            }
            noClasses().that().resideInAPackage(module(module))
                    .should().dependOnClassesThat().resideInAnyPackage(forbidden.toArray(new String[0]))
                    .because("architecture section a.1 allows " + module + " to depend only on " + entry.getValue())
                    .allowEmptyShould(true)
                    .check(classes);
        }
    }

    @Test
    void otherModulesUseOnlyServicesAndDtosOfAModule() {
        for (String module : ALLOWED.keySet()) {
            if (module.equals("infra")) {
                continue;
            }
            String base = ROOT + "." + module;
            noClasses().that().resideOutsideOfPackage(base + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            base + ".controller..", base + ".repository..", base + ".model..", base + ".config..")
                    .because("a module is used through its service ports and dto records only (architecture section a.1)")
                    .allowEmptyShould(true)
                    .check(classes);
        }
    }

    @Test
    void otherModulesUseOnlyTheCatalogueOfEvents() {
        noClasses().that().resideOutsideOfPackage(module("events"))
                .should().dependOnClassesThat(resideInAPackage(module("events")).and(not(resideInAPackage(ROOT + ".events.api.."))))
                .because("from events the other modules use only the catalogue events.api (architecture section a.1)")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void controllersDependOnNoRepositoryAndNoEntity() {
        noClasses().that().resideInAPackage(ROOT + "..controller..")
                .should().dependOnClassesThat().resideInAnyPackage(ROOT + "..repository..", ROOT + "..model..")
                .because("a controller calls services and uses DTOs only (architecture section b.1)")
                .check(classes);
    }

    @Test
    void entitiesLiveInModelPackages() {
        classes().that().areAnnotatedWith("jakarta.persistence.Entity")
                .should().resideInAPackage(ROOT + "..model..")
                .because("entities never leave the model package of their module (architecture section b.1)")
                .check(classes);
    }

    @Test
    void noEntityInAControllerMethodSignature() {
        ArchCondition<JavaMethod> exposeNoEntity = new ArchCondition<>("expose no JPA entity in the signature") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                Set<JavaClass> involved = new LinkedHashSet<>(method.getReturnType().getAllInvolvedRawTypes());
                for (JavaType parameter : method.getParameterTypes()) {
                    involved.addAll(parameter.getAllInvolvedRawTypes());
                }
                for (JavaClass type : involved) {
                    if (type.isAnnotatedWith("jakarta.persistence.Entity")) {
                        events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " exposes the entity " + type.getName()));
                    }
                }
            }
        };
        methods().that().areDeclaredInClassesThat().resideInAPackage(ROOT + "..controller..")
                .should(exposeNoEntity)
                .because("controllers accept and return DTOs only (architecture section b.1)")
                .check(classes);
    }

    @Test
    void plainJavaPackagesImportNoFrameworkAndNoPersistence() {
        noClasses().that().resideInAnyPackage(module("ai"), module("simulation"), ROOT + ".worlds.sdk..", ROOT + ".worlds.robotics..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "jakarta.persistence..", "org.hibernate..", "jakarta.servlet..",
                        "tools.jackson..", "com.fasterxml.jackson..")
                .because("ai, simulation and the world SDK are plain Java (architecture sections a and c)")
                .check(classes);
    }

    @Test
    void worldSdkAndPilotWorldDependOnNothingButTheJdk() {
        noClasses().that().resideInAnyPackage(ROOT + ".worlds.sdk..", ROOT + ".worlds.robotics..")
                .should().dependOnClassesThat(resideInAPackage(ROOT + "..")
                        .and(not(resideInAnyPackage(ROOT + ".worlds.sdk..", ROOT + ".worlds.robotics.."))))
                .because("worlds.sdk and worlds.robotics depend on nothing but the JDK (architecture section a.1)")
                .check(classes);
    }

    @Test
    void aiDependsOnTheWorldSdkOnly() {
        noClasses().that().resideInAPackage(module("ai"))
                .should().dependOnClassesThat(resideInAPackage(ROOT + "..")
                        .and(not(resideInAnyPackage(module("ai"), ROOT + ".worlds.sdk.."))))
                .because("ai depends on worlds.sdk only (architecture section a.1)")
                .check(classes);
    }

    @Test
    void simulationDependsOnTheWorldSdkAndAiOnly() {
        noClasses().that().resideInAPackage(module("simulation"))
                .should().dependOnClassesThat(resideInAPackage(ROOT + "..")
                        .and(not(resideInAnyPackage(module("simulation"), module("ai"), ROOT + ".worlds.sdk.."))))
                .because("simulation depends on worlds.sdk and ai only (architecture section a.1)")
                .check(classes);
    }

    @Test
    void noJackson2DatabindInApplicationCode() {
        noClasses().should().dependOnClassesThat().resideInAPackage("com.fasterxml.jackson.databind..")
                .because("the application uses Jackson 3 (tools.jackson); only the annotations keep the old package")
                .check(classes);
    }
}
