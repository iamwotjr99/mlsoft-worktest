package com.iamwotjr.mlsoft_work.member.domain;

import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberTest {

    @Test
    @DisplayName("ADMIN 권한은 단말 차단/해제 권한 검사를 통과한다")
    void admin_canManageDevice() {
        Member admin = Member.withId(1L, "admin1", Role.ADMIN, "admin-token-001");

        assertThat(admin.canManageDevice()).isTrue();
        assertThatCode(admin::validateCanManageDevice).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("VIEWER 권한이 차단/해제 권한 검사 시도 시 403 FORBIDDEN 예외를 던진다")
    void viewer_validateCanManageDevice_throwsForbidden() {
        Member viewer = Member.withId(2L, "viewer1", Role.VIEWER, "viewer-token-001");

        assertThat(viewer.canManageDevice()).isFalse();
        assertThatThrownBy(viewer::validateCanManageDevice)
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException businessEx = (BusinessException) ex;
                    assertThat(businessEx.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN);
                    assertThat(businessEx.getErrorCode().getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                });
    }
}
