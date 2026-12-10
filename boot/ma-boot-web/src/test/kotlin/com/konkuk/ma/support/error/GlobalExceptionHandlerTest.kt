package com.konkuk.ma.support.error

import com.konkuk.ma.config.BaseApiTest
import com.konkuk.ma.domain.support.api.InquiryCommandApi
import com.konkuk.ma.domain.support.application.InquiryCommandService
import com.ninjasquad.springmockk.MockkBean
import io.kotest.core.spec.style.FunSpec
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get

@WebMvcTest(InquiryCommandApi::class)
@BaseApiTest
class GlobalExceptionHandlerTest(
    private val mockMvc: MockMvc,
    @MockkBean private val inquiryCommandService: InquiryCommandService,
) : FunSpec({

    test("매핑이 없는 path 를 호출하면 404 를 반환한다") {
        mockMvc.get("/api/points")
            .andExpect {
                status { isNotFound() }
                jsonPath("$.code") { value("RESOURCE_NOT_FOUND") }
            }
    }

    test("path 는 있지만 지원하지 않는 HTTP method 로 호출하면 405 를 반환한다") {
        mockMvc.delete("/api/domain/inquiries")
            .andExpect {
                status { isMethodNotAllowed() }
                header { string("Allow", "POST") }
                jsonPath("$.code") { value("METHOD_NOT_ALLOWED") }
            }
    }
})
