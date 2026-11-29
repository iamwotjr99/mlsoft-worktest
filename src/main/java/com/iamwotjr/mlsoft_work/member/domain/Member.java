package com.iamwotjr.mlsoft_work.member.domain;

import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "member")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true, length = 64)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    private Role role;

    @Column(name = "api_token", nullable = false, unique = true, length = 128)
    private String apiToken;

    private Member(Long id, String username, Role role, String apiToken) {
        this.id = id;
        this.username = username;
        this.role = role;
        this.apiToken = apiToken;
    }

    public static Member of(String username, Role role, String apiToken) {
        return new Member(null, username, role, apiToken);
    }

    public static Member withId(Long id, String username, Role role, String apiToken) {
        return new Member(id, username, role, apiToken);
    }

    public boolean canManageDevice() {
        return this.role == Role.ADMIN;
    }

    public void validateCanManageDevice() {
        if (!canManageDevice()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "단말 차단/해제는 ADMIN 권한만 수행할 수 있습니다.");
        }
    }
}
