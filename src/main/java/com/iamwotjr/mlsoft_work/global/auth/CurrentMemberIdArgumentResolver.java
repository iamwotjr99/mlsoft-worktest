package com.iamwotjr.mlsoft_work.global.auth;

import com.iamwotjr.mlsoft_work.global.error.BusinessException;
import com.iamwotjr.mlsoft_work.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@Component
public class CurrentMemberIdArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentMemberId.class)
                && Long.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory
    ) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Object memberId = request.getAttribute(AdminAuthInterceptor.AUTHENTICATED_MEMBER_ID_ATTR);
        if (!(memberId instanceof Long id)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return id;
    }
}
