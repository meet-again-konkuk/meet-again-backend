package com.konkuk.ma.architecture

import com.tngtech.archunit.base.DescribedPredicate
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import com.tngtech.archunit.library.freeze.FreezingArchRule.freeze
import io.kotest.core.spec.style.StringSpec

class SkillRuleArchitectureTest : StringSpec({

    val modules = ProjectModules.load()
    val classes = modules.allClasses
    val domainCore = modules.named(":domain:ma-domain-core")
    val batch = modules.named(":boot:ma-boot-batch")

    fun ArchRule.checkFrozen() = freeze(this).check(classes)

    "infrastructure·batch 모듈에는 @Transactional 을 붙이지 않는다 (code-impl §1-2)" {
        classes().that(modules.belongTo("infrastructure·batch 모듈") { module -> module?.layer == "infrastructure" || module == batch })
            .should(notCarryAnnotation(TRANSACTIONAL))
            .because("트랜잭션 경계는 Service 의 책임이고, 배치는 청크가 트랜잭션을 연다")
            .checkFrozen()
    }

    "domain-core 는 Exposed·Jackson 타입에 의존하지 않는다 (clean-architecture §2)" {
        classes().that(modules.belongTo("domain-core") { it == domainCore })
            .should().onlyDependOnClassesThat(
                DescribedPredicate.not(
                    JavaClass.Predicates.resideInAnyPackage("org.jetbrains.exposed..", "com.fasterxml.jackson.."),
                ),
            )
            .because("영속화·직렬화 라이브러리 타입은 어댑터 모듈에만 둔다")
            .checkFrozen()
    }

    "Service 를 주입받는 것은 진입점(Api·리스너·스케줄러)뿐이다 (clean-architecture §8)" {
        classes().that(WRITTEN_BY_HAND).and(DescribedPredicate.not(ENTRY_POINT))
            .should(notInjectTypesThat("@Service 클래스") { it.isAnnotatedWith(SERVICE) })
            .because("Service 사이·조립 층(Assembler·배치 Reader/Writer/Tasklet)이 Service 를 들면 책임 경계와 트랜잭션이 섞인다")
            .checkFrozen()
    }

    "DAO 는 다른 DAO 를 주입받지 않는다 (db-access §7)" {
        classes().that(NAMED_TYPE).and().haveSimpleNameEndingWith("Dao")
            .should(notInjectTypesThat("*Dao 클래스") { it.simpleName.endsWith("Dao") })
            .because("여러 DAO 를 엮는 것은 *CoreRepository 의 일이다")
            .checkFrozen()
    }

    "infrastructure 모듈은 다른 infrastructure 모듈의 클래스에 의존하지 않는다 (clean-architecture §2)" {
        classes().that(modules.belongTo("infrastructure 모듈") { it?.layer == "infrastructure" })
            .should(notDependOnOtherInfrastructureModule(modules))
            .because("두 어댑터가 같은 것을 다뤄야 하면 application 에 port 를 두고 양쪽이 그 port 를 의존한다")
            .checkFrozen()
    }

    "context 패키지 사이에 순환 의존이 없다 (clean-architecture §2)" {
        slices().matching("com.konkuk.ma.domain.(*)..")
            .should().beFreeOfCycles()
            .because("두 context 가 서로를 부르면 한쪽만 바꿔도 양쪽이 깨진다 — 둘 다 쓰는 owner 없는 타입은 공유 core 로, 나머지는 한 방향만 남긴다")
            .checkFrozen()
    }

    "클래스 이름에 의미 없는 제네릭 접미사를 붙이지 않는다 (code-impl §18)" {
        classes().that(NAMED_TYPE)
            .should(notHaveSimpleNameEndingWithAny(GENERIC_SUFFIXES))
            .because("접미사를 떼도 뜻이 같으면 그 접미사는 소음이다 — references/naming.md")
            .checkFrozen()
    }

    "domain-core 클래스 이름에 표현 계층 접미사를 붙이지 않는다 (code-impl §18)" {
        classes().that(NAMED_TYPE).and(modules.belongTo("domain-core") { it == domainCore })
            .should(notHaveSimpleNameEndingWithAny(PRESENTATION_SUFFIXES))
            .because("View·Response·Request·Dto·Screen 은 표현 계층 이름이다 — references/naming.md")
            .checkFrozen()
    }

    "도메인 객체 메서드는 port 를 파라미터로 받지 않는다 (code-impl §6-1)" {
        val ports = portInterfaces(modules, domainCore)
        classes().that(WRITTEN_BY_HAND).and(modules.belongTo("domain-core 의 도메인 객체") { it == domainCore })
            .and(DescribedPredicate.not(SPRING_BEAN)).and().areNotInterfaces()
            .should(notTakePortParameters(ports))
            .because("port 호출은 Service 의 책임이고, 도메인 메서드는 이미 조회된 데이터만 받는다")
            .checkFrozen()
    }
}) {
    private companion object {
        const val TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional"
        const val SERVICE = "org.springframework.stereotype.Service"
        val SPRING_STEREOTYPES = listOf(
            "org.springframework.stereotype.Component",
            SERVICE,
            "org.springframework.stereotype.Repository",
            "org.springframework.stereotype.Controller",
            "org.springframework.web.bind.annotation.RestController",
            "org.springframework.context.annotation.Configuration",
        )
        val ENTRY_POINT_CLASS_ANNOTATIONS = listOf(
            "org.springframework.web.bind.annotation.RestController",
            "org.springframework.stereotype.Controller",
        )
        val ENTRY_POINT_METHOD_ANNOTATIONS = listOf(
            "org.springframework.kafka.annotation.KafkaListener",
            "org.springframework.scheduling.annotation.Scheduled",
            "org.springframework.context.event.EventListener",
            "org.springframework.transaction.event.TransactionalEventListener",
        )
        val GENERIC_SUFFIXES = listOf("Result", "Data", "Info", "Detail", "Manager", "Util", "Utils", "Helper", "Port", "Adapter")
        val PRESENTATION_SUFFIXES = listOf("View", "Response", "Request", "Dto", "Screen")

        val SPRING_BEAN = DescribedPredicate.describe<JavaClass>("Spring bean") { javaClass ->
            SPRING_STEREOTYPES.any(javaClass::isAnnotatedWith)
        }

        val ENTRY_POINT = DescribedPredicate.describe<JavaClass>("진입점") { javaClass ->
            ENTRY_POINT_CLASS_ANNOTATIONS.any(javaClass::isAnnotatedWith) ||
                javaClass.methods.any { method -> ENTRY_POINT_METHOD_ANNOTATIONS.any(method::isAnnotatedWith) }
        }

        // 외부 제약: Kotlin 컴파일러는 람다를 `Outer$method$1` 같은 클래스로 만들고 바깥 객체를 생성자로 넘긴다.
        private val COMPILED_LAMBDA_SEGMENT = Regex("""\$[a-z0-9]""")

        val WRITTEN_BY_HAND = DescribedPredicate.describe<JavaClass>("손으로 쓴 코드") { javaClass ->
            !javaClass.isAnonymousClass && !javaClass.isLocalClass &&
                !COMPILED_LAMBDA_SEGMENT.containsMatchIn(javaClass.name) &&
                javaClass.simpleName !in setOf("DefaultImpls", "WhenMappings")
        }

        val NAMED_TYPE = DescribedPredicate.describe<JavaClass>("사람이 이름을 지은 타입") { javaClass ->
            WRITTEN_BY_HAND.test(javaClass) && !javaClass.simpleName.endsWith("Kt") && javaClass.simpleName != "Companion"
        }

        fun ProjectModules.belongTo(description: String, predicate: (ProjectModule?) -> Boolean): DescribedPredicate<JavaClass> =
            DescribedPredicate.describe(description) { javaClass -> predicate(moduleOf(javaClass)) }

        fun notCarryAnnotation(annotation: String) = condition("@${annotation.substringAfterLast('.')} 을 달지 않는다") { javaClass, events ->
            if (javaClass.isAnnotatedWith(annotation)) {
                events.add(SimpleConditionEvent.violated(javaClass, "${javaClass.name} 클래스에 @Transactional"))
            }
            javaClass.methods.filter { it.isAnnotatedWith(annotation) }.forEach { method ->
                events.add(SimpleConditionEvent.violated(method, "${method.fullName} 메서드에 @Transactional"))
            }
        }

        fun notInjectTypesThat(description: String, predicate: (JavaClass) -> Boolean) =
            condition("생성자로 $description 를 주입받지 않는다") { javaClass, events ->
                javaClass.constructors.flatMap { it.rawParameterTypes }.distinct().filter(predicate).forEach { injected ->
                    events.add(SimpleConditionEvent.violated(javaClass, "${javaClass.name} 이 ${injected.name} 를 주입받는다"))
                }
            }

        fun notDependOnOtherInfrastructureModule(modules: ProjectModules) =
            condition("다른 infrastructure 모듈의 클래스에 의존하지 않는다") { javaClass, events ->
                val own = modules.moduleOf(javaClass)
                javaClass.directDependenciesFromSelf.map { it.targetClass }.distinct().forEach { target ->
                    val targetModule = modules.moduleOf(target)
                    if (targetModule != null && targetModule != own && targetModule.layer == "infrastructure") {
                        events.add(SimpleConditionEvent.violated(javaClass, "${javaClass.name}($own) → ${target.name}($targetModule)"))
                    }
                }
            }

        fun notHaveSimpleNameEndingWithAny(suffixes: List<String>) =
            condition("이름이 ${suffixes.joinToString("·")} 로 끝나지 않는다") { javaClass, events ->
                suffixes.firstOrNull(javaClass.simpleName::endsWith)?.let { suffix ->
                    events.add(SimpleConditionEvent.violated(javaClass, "${javaClass.name} 이 $suffix 로 끝난다"))
                }
            }

        fun portInterfaces(modules: ProjectModules, domainCore: ProjectModule): Set<String> =
            modules.allClasses
                .filter { modules.moduleOf(it)?.layer == "infrastructure" }
                .flatMap { it.allRawInterfaces }
                .filter { modules.moduleOf(it) == domainCore }
                .map { it.name }
                .toSet()

        fun notTakePortParameters(ports: Set<String>) =
            condition("메서드 파라미터로 port 를 받지 않는다") { javaClass, events ->
                javaClass.methods.filterNot { '$' in it.name }.forEach { method ->
                    method.rawParameterTypes.filter { it.name in ports }.forEach { port ->
                        events.add(SimpleConditionEvent.violated(method, "${method.fullName} 이 port ${port.simpleName} 를 받는다"))
                    }
                }
            }

        fun condition(description: String, check: (JavaClass, ConditionEvents) -> Unit) =
            object : ArchCondition<JavaClass>(description) {
                override fun check(item: JavaClass, events: ConditionEvents) = check(item, events)
            }
    }
}
