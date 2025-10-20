package com.example.demo.mapper;

import com.example.demo.Entity.User;
import com.example.demo.dto.request.UserCreateRequest;
import com.example.demo.dto.response.UserResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface UserMapper {
    User toUser (UserCreateRequest userCreateRequest);
    UserResponse toUserResponse(User user);
}
