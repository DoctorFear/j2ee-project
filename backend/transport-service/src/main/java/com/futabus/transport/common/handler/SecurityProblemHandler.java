package com.futabus.transport.common.handler;

import com.futabus.transport.common.exception.CommonErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class SecurityProblemHandler implements AuthenticationEntryPoint, AccessDeniedHandler, RequestRejectedHandler {
    private final BearerTokenAuthenticationEntryPoint bearerEntryPoint = new BearerTokenAuthenticationEntryPoint();
    private final BearerTokenAccessDeniedHandler bearerDeniedHandler = new BearerTokenAccessDeniedHandler();
    private final ObjectMapper mapper;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception
    ) throws IOException {
        bearerEntryPoint.commence(request, response, exception);
        CommonErrorCode code = response.getStatus() == HttpServletResponse.SC_BAD_REQUEST
                ? CommonErrorCode.COMMON_BAD_REQUEST
                : CommonErrorCode.COMMON_UNAUTHORIZED;
        writeProblem(request, response, code);
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException exception
    ) throws IOException {
        bearerDeniedHandler.handle(request, response, exception);
        writeProblem(request, response, CommonErrorCode.COMMON_FORBIDDEN);
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            RequestRejectedException exception
    ) throws IOException {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        writeProblem(request, response, CommonErrorCode.COMMON_BAD_REQUEST);
    }

    private void writeProblem(
            HttpServletRequest request,
            HttpServletResponse response,
            CommonErrorCode code
    ) throws IOException {
        HttpStatusCode status = HttpStatusCode.valueOf(response.getStatus());
        ProblemDetail problem = TransportProblemDetails.create(status, code);
        problem.setInstance(UriComponentsBuilder.fromPath(request.getRequestURI()).build().toUri());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), problem);
    }
}
