package com.feedback.feedback.modules.user.service.impl;

import com.feedback.feedback.common.cache.CacheEvictionService;
import com.feedback.feedback.common.cache.CacheNames;
import com.feedback.feedback.common.exception.DuplicateResouceException;
import com.feedback.feedback.common.exception.EntityNotFoundException;
import com.feedback.feedback.common.exception.StorageException;
import com.feedback.feedback.common.mapper.UserMapper;
import com.feedback.feedback.common.util.JwtUtil;
import com.feedback.feedback.common.util.StorageService;
import com.feedback.feedback.modules.auth.controller.dto.LoginResponseDto;
import com.feedback.feedback.modules.role.repository.RoleRepository;
import com.feedback.feedback.modules.user.model.dto.UserRequestDto;
import com.feedback.feedback.modules.user.model.dto.UserResponseDto;
import com.feedback.feedback.modules.user.model.entity.UserEntity;
import com.feedback.feedback.modules.user.repository.UserRepository;
import com.feedback.feedback.modules.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;
    private final JwtUtil jwtUtil;
    private final StorageService storageService;
    private final CacheEvictionService cacheEvictionService;

    @Override
    public UserResponseDto createUser(UserRequestDto userRequestDto) {

        UserEntity userEntity = UserMapper.toEntity(userRequestDto);
        if (!userRepository.existsByUsername(userEntity.getUsername())) {
            userEntity.setPassword(passwordEncoder.encode(userEntity.getPassword()));
            userEntity.setActive(Boolean.TRUE);
            userEntity.setRole(roleRepository.findByName("OWNER").orElseThrow(
                    () -> new EntityNotFoundException("El rol OWNER no existe")
            ));
            userEntity = userRepository.save(userEntity);
        } else {
            UserEntity userOld = userRepository.findByUsernameAndActiveFalse(userEntity.getUsername())
                    .orElseThrow(
                            () -> new DuplicateResouceException("Username ya se encuentra en uso"));
            userEntity.setId(userOld.getId());
            userEntity.setActive(Boolean.TRUE);
            userEntity.setRole(userOld.getRole());
            userEntity.setPassword(passwordEncoder.encode(userEntity.getPassword()));
            userEntity.setProfilePictureUrl(userEntity.getProfilePictureUrl());
            userEntity = userRepository.save(userEntity);
        }

        cacheEvictionService.evictUserCaches(userEntity.getId(), userEntity.getUsername(), null);
        return UserMapper.toDto(userEntity);
    }

    @Override
    @Cacheable(value = CacheNames.USER_BY_ID, key = "#id", sync = true)
    public UserResponseDto getUserById(Long id) {
        UserEntity user = userRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El usuario con id " + id + " no existe")
        );
        return UserMapper.toDto(user);
    }

    @Override
    public LoginResponseDto updateUser(Long id, UserRequestDto userRequestDto) {
        if (userRepository.existsByIdAndActiveTrue(id)) {
            UserEntity user = userRepository.findById(id).orElseThrow(
                    () -> new EntityNotFoundException("El usuario con id " + id + " no existe")
            );
            String oldUsername = user.getUsername();
            user.setUsername(userRequestDto.getUsername());
            user.setEmail(userRequestDto.getEmail());
            user = userRepository.save(user);

            cacheEvictionService.evictUserCaches(id, oldUsername, user.getUsername());

            LoginResponseDto response = new LoginResponseDto();
            response.setUser(UserMapper.toDto(user));
            response.setToken(jwtUtil.generateToken(user.getUsername(), user.getRole().getName()));
            return response;
        }
        throw new EntityNotFoundException("El usuario con id " + id + " no se encuentra activo o no existe");
    }

    @Override
    public List<UserResponseDto> getAllUsers() {
        return UserMapper.toListDto(userRepository.findAll());
    }

    @Override
    @Cacheable(value = CacheNames.USERS_ACTIVE, key = "'" + CacheNames.ALL_KEY + "'", sync = true)
    public List<UserResponseDto> getAllActiveUsers() {
        return UserMapper.toListDto(userRepository.findByActiveTrue());
    }

    @Override
    public void deleteUser(Long id) {
        if (userRepository.existsByIdAndActiveTrue(id)) {
            UserEntity userEntity = userRepository.findById(id).orElseThrow(
                    () -> new EntityNotFoundException("El usuario con id " + id + " no existe")
            );
            userEntity.setActive(Boolean.FALSE);
            userRepository.save(userEntity);
            cacheEvictionService.evictUserCaches(id, userEntity.getUsername(), null);
        } else {
            throw new EntityNotFoundException("El usuario con id " + id + " no se encuentra activo o no existe");
        }
    }

    @Override
    public UserResponseDto updateUserProfile(Long id, MultipartFile profilePicture) {
        if (userRepository.existsByIdAndActiveTrue(id)) {
            UserEntity userEntity = userRepository.findById(id).orElseThrow(
                    () -> new EntityNotFoundException("El usuario con id " + id + " no existe")
            );
            if (!profilePicture.isEmpty()) {
                try {
                    String profilePictureUrl = storageService.uploadFile(profilePicture);
                    userEntity.setProfilePictureUrl(profilePictureUrl);
                } catch (IOException e) {
                    throw new StorageException("Error al subir la imagen de perfil", e);
                }
            }
            UserEntity savedUser = userRepository.save(userEntity);
            cacheEvictionService.evictUserProfileCaches(id);
            return UserMapper.toDto(savedUser);
        } else {
            throw new EntityNotFoundException("El usuario con id " + id + " no existe");
        }
    }

    @Override
    public UserResponseDto registerAdmin(UserRequestDto userRequestDto) {

        UserEntity userEntity = UserMapper.toEntity(userRequestDto);
        if (!userRepository.existsByUsername(userEntity.getUsername())) {
            userEntity.setPassword(passwordEncoder.encode(userEntity.getPassword()));
            userEntity.setActive(Boolean.TRUE);
            userEntity.setRole(roleRepository.findByName("ADMIN").orElseThrow(
                    () -> new EntityNotFoundException("El rol ADMIN no existe")));
            userEntity = userRepository.save(userEntity);
        } else {
            userEntity = userRepository.findByUsername(userEntity.getUsername())
                    .orElseThrow(
                            () -> new EntityNotFoundException("Username no se encuentra en la base de datos"));
            userEntity.setActive(Boolean.TRUE);
            userEntity.setRole(roleRepository.findByName("ADMIN").orElseThrow());
            userEntity = userRepository.save(userEntity);
        }
        cacheEvictionService.evictUserCaches(userEntity.getId(), userEntity.getUsername(), null);
        return UserMapper.toDto(userEntity);
    }
}
