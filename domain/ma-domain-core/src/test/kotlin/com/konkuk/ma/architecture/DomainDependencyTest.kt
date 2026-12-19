package com.konkuk.ma.architecture

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import io.kotest.core.spec.style.StringSpec

class DomainDependencyTest : StringSpec({

    val domainClasses = ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages("com.konkuk.ma.domain")

    // TC-4
    "member 도메인은 다른 feature 도메인에 의존하지 않는다 (foundational domain)" {
        noClasses()
            .that().resideInAPackage("..member..")
            .should().dependOnClassesThat()
            .resideInAnyPackage(
                "..auth..",
                "..community..",
                "..matching..",
                "..support..",
                "..xroom..",
                "..withdrawal..",
            )
            .because("member 는 다른 도메인이 의존하는 기반 도메인이다. 역으로 의존하면 순환이 생긴다")
            .check(domainClasses)
    }
})
