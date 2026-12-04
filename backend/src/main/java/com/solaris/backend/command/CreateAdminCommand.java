package com.solaris.backend.command;

import com.solaris.backend.exception.BadRequestException;
import com.solaris.backend.exception.ConflictException;
import com.solaris.backend.service.AdminUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.Scanner;

@Component
@RequiredArgsConstructor
public class CreateAdminCommand implements CommandLineRunner {
    private final AdminUserService adminUserService;

    @Override
    public void run(String... args) {
        if (args.length == 0 || !args[0].equals("create-admin")) {
            return;
        }

        Scanner scanner = new Scanner(System.in);
        System.out.print("Enter name: ");
        String name = scanner.nextLine();
        System.out.print("Enter email: ");
        String email = scanner.nextLine();
        System.out.print("Password: ");
        String password = scanner.nextLine();

        try {
            adminUserService.bootstrapAdministrator(name, email, password);
            System.out.println("Admin user created successfully.");
        } catch (BadRequestException | ConflictException exception) {
            System.out.println(exception.getMessage());
        }
    }
}
