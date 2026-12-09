package com.walletforge.walletbackend.customer.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * `POST /api/v1/customers` request body (docs/api/api-contract.md §1).
 *
 * A Java "record", not a regular class: a record is a compact way to write a class that's just a
 * fixed bundle of fields, with the constructor/getters/equals/hashCode/toString all generated for
 * you — perfect for a DTO ("data transfer object") that only ever holds data in transit, never
 * logic. Jackson (Spring Boot's JSON library) knows how to turn incoming JSON into a record
 * automatically, matching JSON field names to the record's component names.
 *
 * This is a record, not the `Customer` entity — the API never accepts or returns a JPA entity
 * directly (folder-structure doc rule for `api`), so a bad/missing field here can never accidentally
 * reach the database layer.
 */
public record CreateCustomerRequest(
        // Bean Validation annotations: Spring checks these BEFORE the controller method runs
        // (triggered by @Valid in CustomerController). Each one that fails adds one entry to the
        // 400 VALIDATION_FAILED response's fieldErrors list.
        @NotBlank // rejects null, "", and "   " (whitespace-only)
        @Size(min = 2, max = 150) // must match V1__create_customer.sql's full_name VARCHAR(150)
        String fullName,

        @NotBlank
        @Email // must look like an email address (has an @, a domain, ...)
        @Size(max = 254) // matches V1's email VARCHAR(254)
        String email,

        // E.164 is the international phone number standard: a leading '+', then 8-15 digits, the
        // first of which is never 0 (e.g. +639171234567). @Pattern checks the string against a
        // regular expression; "message" is what shows up in fieldErrors if it doesn't match.
        @NotBlank
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "must be E.164 format, e.g. +639171234567")
        String phone) {
}
