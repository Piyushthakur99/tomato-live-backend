package com.tomato.live;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.*;

@Configuration @EnableMethodSecurity
public class SecurityConfig {
 @Bean PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder();}
 @Bean SecurityFilterChain security(HttpSecurity http, JwtFilter filter,ObjectMapper mapper)throws Exception{
  http.csrf(AbstractHttpConfigurer::disable).formLogin(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable)
   .sessionManagement(s->s.sessionCreationPolicy(org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.requestMatchers("/healthz","/api/auth/**","/api/payments/webhook","/docs/**","/swagger-ui/**","/v3/api-docs/**","/actuator/**").permitAll()
    .requestMatchers("/api/eval/**").permitAll().anyRequest().authenticated())
   .exceptionHandling(e->e.authenticationEntryPoint((request,response,exception)->writeError(mapper,request,response,401,"UNAUTHORIZED","Authentication required"))
    .accessDeniedHandler((request,response,exception)->writeError(mapper,request,response,403,"FORBIDDEN","Forbidden")))
   .addFilterBefore(filter,UsernamePasswordAuthenticationFilter.class);
  return http.build();
 }
 private static void writeError(ObjectMapper mapper,HttpServletRequest request,HttpServletResponse response,int status,String code,String message)throws IOException{
  response.setStatus(status);response.setContentType("application/json");
  mapper.writeValue(response.getOutputStream(),new ApiDtos.ErrorResponse(java.time.Instant.now().toString(),status,code,message,request.getRequestURI()));
 }
 @Component
 static class JwtFilter extends OncePerRequestFilter {
  private final JwtService jwt;
  JwtFilter(JwtService jwt){this.jwt=jwt;}
  protected void doFilterInternal(HttpServletRequest r,HttpServletResponse res,FilterChain chain)throws IOException,ServletException{
   String h=r.getHeader("Authorization");
   if(h!=null&&h.startsWith("Bearer ")){
    try{var c=jwt.parse(h.substring(7));var role=c.get("role",String.class);var auth=new UsernamePasswordAuthenticationToken(c.getSubject(),"",
      List.of(new SimpleGrantedAuthority("ROLE_"+role)));SecurityContextHolder.getContext().setAuthentication(auth);}catch(Exception e){/* invalid token */}
   }
   chain.doFilter(r,res);
  }
 }
}
