package com.alertflow.architecture;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/** Paket kuralları (PRD 4.1, QA-8). */
class ArchitectureTest {

	private static final String ROOT = "com.alertflow.";

	private static JavaClasses classes;

	@BeforeAll
	static void importClasses() {
		classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
			.importPackages("com.alertflow");
	}

	@Test
	@DisplayName("QA-8 backend paketleri arasında döngüsel bağımlılık yok")
	void noPackageCycles() {
		slices().matching("com.alertflow.(*)..").should().beFreeOfCycles().check(classes);
	}

	@Test
	@DisplayName("QA-8 PRD 4.1 hiçbir paket başka bir paketin repository'sine doğrudan erişmez")
	void noForeignRepositoryAccess() {
		classes().should(notAccessRepositoriesOfOtherPackages()).check(classes);
	}

	private static ArchCondition<JavaClass> notAccessRepositoriesOfOtherPackages() {
		return new ArchCondition<>("başka paketin repository'sine erişmemeli") {
			@Override
			public void check(JavaClass origin, ConditionEvents events) {
				for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
					JavaClass target = dependency.getTargetClass();
					String name = target.getSimpleName();
					boolean repository = name.endsWith("Repository") || name.endsWith("Repositories");
					if (repository && target.getPackageName().startsWith(ROOT)
							&& !module(target).equals(module(origin))) {
						events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
					}
				}
			}
		};
	}

	/** {@code com.alertflow.<modül>.…} içindeki modül adı. */
	private static String module(JavaClass javaClass) {
		String rest = javaClass.getPackageName().substring(ROOT.length());
		int dot = rest.indexOf('.');
		return dot < 0 ? rest : rest.substring(0, dot);
	}

}
