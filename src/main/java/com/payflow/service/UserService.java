package com.payflow.service;

import com.payflow.dto.UserCreateRequest;
import com.payflow.entity.User;
import com.payflow.exception.DuplicateEmailException;
import com.payflow.exception.ResourceNotFoundException;
import com.payflow.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User register(UserCreateRequest request) {
        if (userRepository.findByEmail(request.email()).isPresent()) {
            throw new DuplicateEmailException("A user with email " + request.email() + " already exists");
        }
        String hashedPassword = passwordEncoder.encode(request.password());
        User user = new User(request.fullName(), request.email(), request.phone(), hashedPassword);
        return userRepository.save(user);
    }

    @Transactional
    public User verify(Long id) {
        User user = getByIdOrThrow(id);
        user.verify();
        return user;
    }

    @Transactional(readOnly = true)
    public User getByIdOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User " + id + " not found"));
    }
}
