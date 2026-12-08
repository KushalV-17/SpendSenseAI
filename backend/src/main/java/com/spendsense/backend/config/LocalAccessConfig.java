package com.spendsense.backend.config;

import java.net.URI;
import java.util.Set;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/** Local-owner mode has no sign-in and must not be exposed to the network. */
@Configuration
public class LocalAccessConfig {
    public LocalAccessConfig(@Value("${server.address:127.0.0.1}") String address){
        if(!Set.of("127.0.0.1","::1","[::1]").contains(address))throw new IllegalStateException("Local account mode requires a numeric loopback server.address. Add authentication before remote hosting.");
    }
    @Bean @Order(0) OncePerRequestFilter localAccessFilter(){return new OncePerRequestFilter(){
        @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{
            res.setHeader("Cache-Control","no-store");res.setHeader("X-Content-Type-Options","nosniff");res.setHeader("Referrer-Policy","no-referrer");res.setHeader("X-Frame-Options","DENY");
            if(req.getRequestURI().startsWith("/api/")||req.getRequestURI().equals("/health")){
                if(!safeHost(req.getServerName())){reject(res);return;}
                String origin=req.getHeader("Origin");
                // Browser requests from other sites, including HTML multipart forms, never reach local-owner APIs.
                if("cross-site".equals(req.getHeader("Sec-Fetch-Site"))||(origin!=null&&!allowedOrigin(origin,req))){reject(res);return;}
            }
            chain.doFilter(req,res);
        }
    };}
    static boolean safeHost(String host){return Set.of("localhost","127.0.0.1","::1","[::1]").contains(host);}
    static boolean allowedOrigin(String origin,HttpServletRequest req){
        try{URI uri=URI.create(origin);int port=uri.getPort()==-1?("https".equals(uri.getScheme())?443:80):uri.getPort();
            return "http".equals(uri.getScheme())&&safeHost(uri.getHost())&&uri.getRawUserInfo()==null&&uri.getRawQuery()==null&&uri.getRawFragment()==null
                &&(uri.getRawPath()==null||uri.getRawPath().isEmpty())&&(port==5173||(port==req.getServerPort()&&uri.getHost().equals(req.getServerName())));
        }catch(Exception e){return false;}
    }
    private static void reject(HttpServletResponse res)throws IOException{res.setStatus(403);res.setContentType("application/json");res.getWriter().write("{\"message\":\"Access is restricted to the local application.\"}");}
}
