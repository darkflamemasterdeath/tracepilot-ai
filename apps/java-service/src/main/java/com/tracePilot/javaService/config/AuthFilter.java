package com.tracePilot.javaService.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tracePilot.javaService.entity.ObsProject;
import com.tracePilot.javaService.mapper.ObsProjectMapper;
import com.tracePilot.javaService.service.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 人通道鉴权：/api/** 一律要求带有效 JWT。
 * 豁免名单——机器通道（SDK 上报 ingest、源图上传 sourcemaps）走 appKey，不参与登录体系；
 * 登录接口自身、CORS 预检也放行。
 * 另含项目归属校验：带 appKey 参数的请求，必须是该 appKey 的 owner——防横向越权。
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final ObsProjectMapper projectMapper;

    public AuthFilter(JwtService jwtService, ObsProjectMapper projectMapper) {
        this.jwtService = jwtService;
        this.projectMapper = projectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        return path.startsWith("/api/v1/auth/")
                || path.startsWith("/api/v1/ingest/")
                || path.startsWith("/api/v1/sourcemaps/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            reject(response, 401, "unauthorized");
            return;
        }
        JwtService.LoginUser user = jwtService.verify(header.substring(7));
        if (user == null) {
            reject(response, 401, "unauthorized");
            return;
        }
        // 把登录人挂到请求上，下游（如建项目记归属）直接取
        request.setAttribute("uid", user.id());
        request.setAttribute("username", user.username());

        // 项目归属校验：带着 appKey 来的，必须是它的 owner
        String appKey = request.getParameter("appKey");
        if (appKey != null && !appKey.isEmpty()) {
            ObsProject project = projectMapper.selectOne(
                    new LambdaQueryWrapper<ObsProject>().eq(ObsProject::getAppKey, appKey)
            );
            if (project == null || !user.id().equals(project.getOwnerId())) {
                reject(response, 403, "forbidden");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, int status, String error) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + error + "\"}");
    }
}
