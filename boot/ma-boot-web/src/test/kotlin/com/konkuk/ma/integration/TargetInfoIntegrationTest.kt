package com.konkuk.ma.integration

import com.fasterxml.jackson.databind.ObjectMapper
import com.konkuk.ma.domain.auth.entity.table.RefreshTokenTable
import com.konkuk.ma.domain.matching.entity.table.TargetInfoTable
import com.konkuk.ma.domain.member.entity.table.MemberTable
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.LocalDateTime
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.deleteAll
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.insertAndGetId
import org.jetbrains.exposed.sql.transactions.transaction
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.test.context.ActiveProfiles
import com.konkuk.ma.extension.getJson
import com.konkuk.ma.extension.postJson
import org.springframework.test.web.servlet.MockMvc

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TargetInfoIntegrationTest(
    private val mockMvc: MockMvc,
    private val mapper: ObjectMapper
) : FunSpec({

    val passwordEncoder = BCryptPasswordEncoder()

    beforeSpec {
        transaction {
            SchemaUtils.create(MemberTable, RefreshTokenTable, TargetInfoTable)
        }
    }

    afterEach {
        transaction {
            TargetInfoTable.deleteAll()
            RefreshTokenTable.deleteAll()
            MemberTable.deleteAll()
        }
    }

    afterSpec {
        transaction {
            SchemaUtils.drop(TargetInfoTable, RefreshTokenTable, MemberTable)
        }
    }

    fun insertMember(
        email: String = "target-info-test@example.com",
        rawPassword: String = "password123"
    ): Long {
        return transaction {
            MemberTable.insertAndGetId {
                it[MemberTable.email] = email
                it[password] = passwordEncoder.encode(rawPassword)
                it[nickname] = "테스터-$email"
                it[gender] = "MALE"
                it[phoneNumber] = "01012345678"
                it[name] = "김테스트"
                it[birthDate] = LocalDate.of(1990, 1, 1)
                it[region] = "SEOUL"
            }.value
        }
    }

    fun insertTargetInfo(
        registerId: Long,
        name: String = "홍길동",
        deleted: Boolean = false
    ) {
        transaction {
            TargetInfoTable.insert {
                it[TargetInfoTable.registerId] = registerId
                it[TargetInfoTable.name] = name
                it[targetGender] = "FEMALE"
                it[TargetInfoTable.deleted] = deleted
                if (deleted) {
                    it[deletedDate] = LocalDateTime.now()
                }
            }
        }
    }

    fun login(email: String, password: String): String {
        val request = mapOf("email" to email, "password" to password)
        val result = mockMvc.postJson("/api/auth/login") {
            content = mapper.writeValueAsString(request)
        }
            .andExpect { status { isOk() } }
            .andReturn()

        return mapper.readTree(result.response.contentAsString).get("accessToken").asText()
    }

    context("POST /api/target-infos") {

        test("로그인 후 찾는 사람 정보를 등록하면 성공한다") {
            val email = "targetinfo-e2e@example.com"
            val password = "password123"
            insertMember(email = email, rawPassword = password)
            val accessToken = login(email, password)

            val request = mapOf(
                "name" to "홍길동",
                "middleNumber" to "1234",
                "lastNumber" to "5678",
                "year" to 1999,
                "month" to 12,
                "day" to 31,
                "region" to "SEOUL"
            )

            val result = mockMvc.postJson("/api/target-infos") {
                content = mapper.writeValueAsString(request)
                authorization("Bearer $accessToken")
            }
                .andExpect { status { isCreated() } }
                .andReturn()

            val response = mapper.readTree(result.response.contentAsString)
            response.get("targetInfoId").asText().isNotBlank() shouldBe true
            response.get("registerEmail").asText() shouldBe email
        }

        test("인증 토큰 없이 찾는 사람 정보를 등록하면 401이 반환된다") {
            val request = mapOf(
                "name" to "홍길동",
                "region" to "SEOUL"
            )

            mockMvc.postJson("/api/target-infos") {
                content = mapper.writeValueAsString(request)
            }
                .andExpect { status { isUnauthorized() } }
        }
    }

    context("GET /api/target-infos/me/status") {

        test("등록한 찾는 사람이 없으면 hasRegisteredTarget=false, targetInfoCount=0을 반환한다") {
            val email = "status-empty@example.com"
            val password = "password123"
            insertMember(email = email, rawPassword = password)
            val accessToken = login(email, password)

            val result = mockMvc.getJson("/api/target-infos/me/status") {
                authorization("Bearer $accessToken")
            }
                .andExpect { status { isOk() } }
                .andReturn()

            val response = mapper.readTree(result.response.contentAsString)
            response.get("hasRegisteredTarget").asBoolean() shouldBe false
            response.get("targetInfoCount").asInt() shouldBe 0
        }

        test("등록한 찾는 사람이 있으면 hasRegisteredTarget=true, 등록 수를 반환한다") {
            val email = "status-registered@example.com"
            val password = "password123"
            val memberId = insertMember(email = email, rawPassword = password)
            val accessToken = login(email, password)
            val registeredCount = 2
            repeat(registeredCount) { insertTargetInfo(registerId = memberId) }

            val result = mockMvc.getJson("/api/target-infos/me/status") {
                authorization("Bearer $accessToken")
            }
                .andExpect { status { isOk() } }
                .andReturn()

            val response = mapper.readTree(result.response.contentAsString)
            response.get("hasRegisteredTarget").asBoolean() shouldBe true
            response.get("targetInfoCount").asInt() shouldBe registeredCount
        }

        test("soft-deleted 찾는 사람은 카운트에서 제외되고 활성 수만 반환한다") {
            val email = "status-soft-deleted@example.com"
            val password = "password123"
            val memberId = insertMember(email = email, rawPassword = password)
            val accessToken = login(email, password)
            val activeCount = 2
            repeat(activeCount) { insertTargetInfo(registerId = memberId) }
            insertTargetInfo(registerId = memberId, deleted = true)

            val result = mockMvc.getJson("/api/target-infos/me/status") {
                authorization("Bearer $accessToken")
            }
                .andExpect { status { isOk() } }
                .andReturn()

            val response = mapper.readTree(result.response.contentAsString)
            response.get("hasRegisteredTarget").asBoolean() shouldBe true
            response.get("targetInfoCount").asInt() shouldBe activeCount
        }

        test("다른 회원이 등록한 찾는 사람은 카운트에 포함되지 않는다") {
            val email = "status-owner@example.com"
            val password = "password123"
            val myId = insertMember(email = email, rawPassword = password)
            val otherId = insertMember(email = "status-other@example.com", rawPassword = password)
            val accessToken = login(email, password)
            val myCount = 1
            insertTargetInfo(registerId = myId)
            repeat(2) { insertTargetInfo(registerId = otherId) }

            val result = mockMvc.getJson("/api/target-infos/me/status") {
                authorization("Bearer $accessToken")
            }
                .andExpect { status { isOk() } }
                .andReturn()

            val response = mapper.readTree(result.response.contentAsString)
            response.get("hasRegisteredTarget").asBoolean() shouldBe true
            response.get("targetInfoCount").asInt() shouldBe myCount
        }

        test("인증 토큰 없이 등록 상태를 조회하면 401이 반환된다") {
            mockMvc.getJson("/api/target-infos/me/status") {}
                .andExpect { status { isUnauthorized() } }
        }
    }
})
