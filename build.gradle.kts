plugins {
	kotlin("jvm") version "1.9.25"
	kotlin("plugin.spring") version "1.9.25"
	id("org.springframework.boot") version "3.3.4"
	id("io.spring.dependency-management") version "1.1.6"
	id("io.gitlab.arturbosch.detekt") version "1.23.8" apply false
}

allprojects {
	repositories {
		mavenCentral()
		maven("https://jitpack.io")
	}
}

subprojects {
	apply(plugin = "org.springframework.boot")
	apply(plugin = "io.spring.dependency-management")
	apply(plugin = "kotlin")
	apply(plugin = "kotlin-spring")
	apply(plugin = "kotlin-kapt")
	apply(plugin = "io.gitlab.arturbosch.detekt")

	// 외부 제약: AWS SDK apache5-client 2.46.x는 httpclient5·httpcore5 5.4+를 요구하며 Spring Boot BOM의 5.3.1·5.2.5에서는 S3Client 생성 시 NoClassDefFoundError가 발생한다.
	ext["httpclient5.version"] = "5.6.1"
	ext["httpcore5.version"] = "5.4.3"

	if (project.name != "ma-config-logging") {
		dependencies {
			implementation(project(":config:ma-config-logging"))
		}
	}

	dependencies {

		testImplementation("io.kotest:kotest-runner-junit5-jvm:5.5.5")
		testImplementation("io.kotest:kotest-assertions-core-jvm:5.5.5")
		testImplementation("io.kotest:kotest-extensions-jvm:5.5.5")
		testImplementation("io.kotest:kotest-property-jvm:5.5.5")
		testImplementation("io.kotest.extensions:kotest-extensions-spring:1.1.2")

		testImplementation("com.ninja-squad:springmockk:4.0.0")
	}

	group = "com.s2w"
	version = "0.0.1-SNAPSHOT"
	tasks.register("prepareKotlinBuildScriptModel"){}

	java {
		toolchain {
			languageVersion.set(JavaLanguageVersion.of(21))
		}
	}

	tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
		kotlinOptions {
			freeCompilerArgs = freeCompilerArgs + "-Xjsr305=strict"
		}
	}

	tasks.withType<Test> {
		useJUnitPlatform()
	}

	extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
		buildUponDefaultConfig = false
		config.setFrom(rootProject.file("config/detekt/detekt.yml"))
		// 외부 제약: detektMain 은 baseline 파일 이름 뒤에 -main 을 붙여 읽는다(config/detekt/baseline/<모듈>-main.xml).
		baseline = rootProject.file("config/detekt/baseline/${project.name}.xml")
	}
	tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
		reports {
			html.required.set(false)
			sarif.required.set(false)
			md.required.set(false)
			txt.required.set(false)
		}
	}
	// 외부 제약: type resolution 이 없는 detekt 태스크는 ForbiddenMethodCall 을 조용히 건너뛴다.
	tasks.named("detekt") { enabled = false }
	tasks.named("check") { dependsOn("detektMain") }
	// 외부 제약: Spring dependency-management 가 kotlin.version 을 detekt classpath 에도 강제해 detekt 실행이 거부된다.
	configurations.matching { it.name == "detekt" }.configureEach {
		resolutionStrategy.eachDependency {
			if (requested.group == "org.jetbrains.kotlin") {
				useVersion(io.gitlab.arturbosch.detekt.getSupportedKotlinVersion())
			}
		}
	}
}

tasks.named("bootJar") {
	enabled = false
}

tasks.named("jar") {
	enabled = false
}
