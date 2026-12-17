package com.example.v_sat_compass.ui.auth;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import com.example.v_sat_compass.data.model.AuthResponse;
import com.example.v_sat_compass.data.model.UpdateProfileRequest;
import com.example.v_sat_compass.data.model.UserProfile;
import com.example.v_sat_compass.data.repository.AuthRepository;
import com.example.v_sat_compass.data.repository.Resource;

public class AuthViewModel extends ViewModel {

    private final AuthRepository authRepository = new AuthRepository();

    public LiveData<Resource<AuthResponse>> login(String email, String password) {
        return authRepository.login(email, password);
    }

    public LiveData<Resource<AuthResponse>> register(String email, String password, String fullName) {
        return authRepository.register(email, password, fullName);
    }

    public LiveData<Resource<AuthResponse>> loginWithGoogle(String idToken, String deviceInfo) {
        return authRepository.loginWithGoogle(idToken, deviceInfo);
    }

    public LiveData<Resource<String>> forgotPassword(String email) {
        return authRepository.forgotPassword(email);
    }

    public LiveData<Resource<String>> resetPassword(String token, String newPassword) {
        return authRepository.resetPassword(token, newPassword);
    }

    public LiveData<Resource<String>> sendVerifyEmail() {
        return authRepository.sendVerifyEmail();
    }

    public LiveData<Resource<UserProfile>> confirmVerifyEmail(String otp) {
        return authRepository.confirmVerifyEmail(otp);
    }

    public LiveData<Resource<UserProfile>> updateProfile(UpdateProfileRequest request) {
        return authRepository.updateProfile(request);
    }

    public LiveData<Resource<String>> deleteMyAccount(String password) {
        return authRepository.deleteMyAccount(password);
    }

    public LiveData<Resource<String>> deleteMyAccount(String password, String googleIdToken) {
        return authRepository.deleteMyAccount(password, googleIdToken);
    }

    public LiveData<Resource<UserProfile>> getMe() {
        return authRepository.getMe();
    }

    public void logout() {
        authRepository.logout();
    }
}
