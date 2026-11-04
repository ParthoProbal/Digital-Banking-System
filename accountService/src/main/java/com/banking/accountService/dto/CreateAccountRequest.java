package com.banking.accountService.dto;

import java.math.BigDecimal;

import com.banking.accountService.entity.AccountType;

import jakarta.persistence.Column;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor 
@AllArgsConstructor 
public class CreateAccountRequest {

    @NotBlank(message="Account Holder name is Required")
    private String accountHolderName;

    @NotBlank(message="Email is Required")
    @Email(message="Invalid Email Format")
    private String email;
    
    
    @NotBlank(message="Phone no. is Required")
    private String phone;

    @NotNull(message="Account type is required")
    private AccountType accountType;

    @NotNull(message="Initial Deposit is Required")
    @Positive(message="Iniitial deposit must be Positive")
    private BigDecimal initialDeposit;
}
