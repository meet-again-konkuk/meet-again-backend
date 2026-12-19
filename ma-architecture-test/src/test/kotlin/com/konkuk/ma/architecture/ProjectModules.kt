package com.konkuk.ma.architecture

import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import java.nio.file.Path

class ProjectModules private constructor(
    private val modules: List<ProjectModule>,
) {
    val allClasses: JavaClasses = ClassFileImporter().importPaths(modules.flatMap { it.classesDirs })

    private val moduleByClassName: Map<String, ProjectModule> =
        allClasses.mapNotNull { javaClass -> moduleContaining(javaClass)?.let { javaClass.name to it } }.toMap()

    fun moduleOf(javaClass: JavaClass): ProjectModule? = moduleByClassName[javaClass.name]

    fun named(gradlePath: String): ProjectModule = modules.first { it.gradlePath == gradlePath }

    private fun moduleContaining(javaClass: JavaClass): ProjectModule? {
        val location = javaClass.source.orElse(null)?.uri?.let(Path::of) ?: return null
        return modules.firstOrNull { module -> module.classesDirs.any(location::startsWith) }
    }

    companion object {
        fun load(): ProjectModules {
            val spec = System.getProperty("architecture.modules")
                ?: throw IllegalStateException("architecture.modules 시스템 속성이 없다 — Gradle test 태스크로 실행해야 한다")
            return ProjectModules(spec.split("|").map(ProjectModule::parse))
        }
    }
}

class ProjectModule(
    val gradlePath: String,
    val classesDirs: List<Path>,
) {
    val layer: String = gradlePath.removePrefix(":").substringBefore(":")

    override fun toString(): String = gradlePath

    companion object {
        fun parse(entry: String): ProjectModule {
            val (path, dirs) = entry.split("=", limit = 2)
            val existingDirs = dirs.split(";").filter(String::isNotBlank).map(Path::of).filter { it.toFile().isDirectory }
            return ProjectModule(path, existingDirs)
        }
    }
}
