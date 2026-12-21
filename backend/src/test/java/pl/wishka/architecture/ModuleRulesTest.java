package pl.wishka.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module boundaries (CLAUDE.md §5): package by feature, modules talk only through each other's {@code api} package
 * (services, events, DTOs), never through repositories or internals. {@code common} is shared by everyone.
 *
 * <p>The layout stays compatible with Spring Modulith (D-34).
 */
@AnalyzeClasses(packages = "pl.wishka", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleRulesTest {

    private static final String ROOT = "pl.wishka.";

    @ArchTest
    static final ArchRule featureModulesHaveNoCycles =
            slices().matching("pl.wishka.(*)..").should().beFreeOfCycles().allowEmptyShould(true);

    @ArchTest
    static final ArchRule modulesUseOnlyOtherModulesApi = classes()
            .that()
            .resideInAPackage("pl.wishka..")
            .should(onlyDependOnOtherModulesThroughTheirApi())
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule commonDoesNotDependOnFeatures = noClasses()
            .that()
            .resideInAPackage("pl.wishka.common..")
            .should()
            .dependOnClassesThat(isInFeatureModule())
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule webLayerDoesNotUseRepositories = noClasses()
            .that()
            .resideInAPackage("..web..")
            .should()
            .dependOnClassesThat()
            .areAssignableTo(Repository.class)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule entitiesStayOutOfTheWebLayer = noClasses()
            .that()
            .resideInAPackage("..web..")
            .should()
            .dependOnClassesThat()
            .areAnnotatedWith(Entity.class)
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule controllersLiveInWebPackages = classes()
            .that()
            .areAnnotatedWith(RestController.class)
            .should()
            .resideInAPackage("..web..")
            .allowEmptyShould(true);

    /**
     * Spoiler protection, layer 1 (golden rule 1): owner-facing controllers and owner DTOs know nothing about
     * reservations or about the giver and public views.
     */
    @ArchTest
    static final ArchRule ownerSideDoesNotKnowGiverViews = noClasses()
            .that(areOwnerFacing())
            .should()
            .dependOnClassesThat(showReservations())
            .allowEmptyShould(false);

    /** Nothing an owner DTO contains, at any depth, may lead to a reservation, giver or public view. */
    @ArchTest
    static final ArchRule ownerDtosNeverReachGiverViews = noClasses()
            .that()
            .haveNameMatching(".*[.$]Owner[A-Za-z]*(Detail|Summary|Response|Shares|Share|List|Item|Member|Invitation)")
            .should()
            .transitivelyDependOnClassesThat(showReservations())
            .allowEmptyShould(false);

    /** Reservations know about items and lists, never the other way round. */
    @ArchTest
    static final ArchRule coreModulesDoNotDependOnReservations = noClasses()
            .that()
            .resideInAnyPackage(
                    "pl.wishka.item..",
                    "pl.wishka.wishlist..",
                    "pl.wishka.circle..",
                    "pl.wishka.user..",
                    "pl.wishka.notification..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("pl.wishka.reservation..")
            .allowEmptyShould(false);

    private static ArchCondition<JavaClass> onlyDependOnOtherModulesThroughTheirApi() {
        return new ArchCondition<>("only depend on other modules through their api package") {
            @Override
            public void check(JavaClass origin, ConditionEvents events) {
                Optional<String> originModule = module(origin);
                for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                    JavaClass target = dependency.getTargetClass();
                    Optional<String> targetModule = module(target);
                    if (targetModule.isEmpty() || targetModule.equals(originModule)) {
                        continue;
                    }
                    String apiPackage = ROOT + targetModule.get() + ".api";
                    if (!target.getPackageName().startsWith(apiPackage)) {
                        events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                    }
                }
            }
        };
    }

    private static DescribedPredicate<JavaClass> areOwnerFacing() {
        return DescribedPredicate.describe(
                "are owner-facing (..web.owner.. or controllers under /api/me)",
                javaClass -> javaClass.getPackageName().contains(".web.owner")
                        || (javaClass.isAnnotatedWith(RequestMapping.class)
                                && Arrays.stream(javaClass
                                                .getAnnotationOfType(RequestMapping.class)
                                                .value())
                                        .anyMatch(path -> path.startsWith("/api/me"))));
    }

    private static DescribedPredicate<JavaClass> showReservations() {
        return DescribedPredicate.describe(
                "belong to the reservation module or to giver or public views",
                javaClass -> javaClass.getPackageName().startsWith(ROOT + "reservation")
                        || (javaClass.getPackageName().startsWith(ROOT)
                                && javaClass.getName().matches(".*[.$](Giver|Public)[A-Za-z$]*")));
    }

    private static DescribedPredicate<JavaClass> isInFeatureModule() {
        return DescribedPredicate.describe(
                "are in a feature module", javaClass -> module(javaClass).isPresent());
    }

    /** Feature module of a class, e.g. {@code item} for {@code pl.wishka.item.web.ItemController}. */
    private static Optional<String> module(JavaClass javaClass) {
        String packageName = javaClass.getPackageName();
        if (!packageName.startsWith(ROOT)) {
            return Optional.empty();
        }
        String rest = packageName.substring(ROOT.length());
        String module = rest.contains(".") ? rest.substring(0, rest.indexOf('.')) : rest;
        return module.equals("common") || module.isEmpty() ? Optional.empty() : Optional.of(module);
    }
}
