package com.sangyunpark99.dropx.auth;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.exception.GlobalErrorCode;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

public class LoginUserArgumentResolver implements HandlerMethodArgumentResolver {

    public static final String USER_ID_HEADER = "X-User-Id";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(LoginUser.class)
                && Long.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        String header = webRequest.getHeader(USER_ID_HEADER);

        if(header == null || header.isBlank()) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }

        try {
            return Long.valueOf(header.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
    }
}
