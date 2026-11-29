package com.iamwotjr.mlsoft_work.global.auth;

import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import com.iamwotjr.mlsoft_work.member.domain.Member;
import com.iamwotjr.mlsoft_work.member.domain.Role;
import com.iamwotjr.mlsoft_work.member.service.MemberService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class AdminAuthInterceptor implements HandlerInterceptor {

    public static final String AUTHENTICATED_MEMBER_ID_ATTR = "authenticatedMemberId";
    private static final String BEARER_PREFIX = "Bearer ";

    private final MemberService memberService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authorization Bearer 토큰이 필요합니다.");
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        Member member = memberService.authenticate(token);

        if (handler instanceof HandlerMethod handlerMethod) {
            RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
            if (requireRole != null && requireRole.value() == Role.ADMIN) {
                member.validateCanManageDevice();
            }
        }

        request.setAttribute(AUTHENTICATED_MEMBER_ID_ATTR, member.getId());
        return true;
    }
}
