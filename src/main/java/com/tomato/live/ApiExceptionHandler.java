package com.tomato.live;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestControllerAdvice
public class ApiExceptionHandler {
 @ExceptionHandler(ApiException.class)
 ResponseEntity<ApiDtos.ErrorResponse> handle(ApiException e,HttpServletRequest r){
  return ResponseEntity.status(e.status).body(new ApiDtos.ErrorResponse(Instant.now().toString(),e.status.value(),e.code,e.getMessage(),r.getRequestURI()));
 }
 @ExceptionHandler({MethodArgumentNotValidException.class,ConstraintViolationException.class,IllegalArgumentException.class,
  HttpMessageNotReadableException.class,MissingServletRequestParameterException.class,MethodArgumentTypeMismatchException.class,MissingRequestHeaderException.class})
 ResponseEntity<ApiDtos.ErrorResponse> validation(Exception e,HttpServletRequest r){
  return ResponseEntity.badRequest().body(new ApiDtos.ErrorResponse(Instant.now().toString(),400,"VALIDATION_ERROR","Invalid request",r.getRequestURI()));
 }
 @ExceptionHandler(AccessDeniedException.class)
 ResponseEntity<ApiDtos.ErrorResponse> denied(HttpServletRequest r){
  return ResponseEntity.status(403).body(new ApiDtos.ErrorResponse(Instant.now().toString(),403,"FORBIDDEN","Forbidden",r.getRequestURI()));
 }
 @ExceptionHandler(Exception.class)
 ResponseEntity<ApiDtos.ErrorResponse> other(Exception e,HttpServletRequest r){
  return ResponseEntity.status(500).body(new ApiDtos.ErrorResponse(Instant.now().toString(),500,"INTERNAL_ERROR","Internal server error",r.getRequestURI()));
 }
 static class ApiException extends RuntimeException {
  HttpStatus status; String code;
  ApiException(HttpStatus status,String code,String message){super(message);this.status=status;this.code=code;}
 }
}
