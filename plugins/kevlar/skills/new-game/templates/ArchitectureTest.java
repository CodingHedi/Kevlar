package com.example.game;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.example.game", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule the_rules_of_the_game_do_not_draw =
            noClasses()
                    .that()
                    .resideInAPackage("..world..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.badlogic.gdx",
                            "com.badlogic.gdx.graphics..",
                            "com.badlogic.gdx.scenes..",
                            "com.badlogic.gdx.audio..")
                    .because("a test must be able to run them without a window");
}
