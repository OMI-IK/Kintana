package com.omik.myapplication.data.auth

object AuthFormValidation {
    fun normalizedEmail(email: String): String = email.trim()

    fun emailError(email: String): String? = when {
        email.isBlank() -> "Saisissez votre adresse e-mail."
        !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(normalizedEmail(email)) ->
            "Saisissez une adresse e-mail valide."
        else -> null
    }

    fun credentialsError(email: String, password: String, confirmation: String? = null): String? {
        emailError(email)?.let { return it }
        if (password.isEmpty()) return "Saisissez votre mot de passe."
        if (confirmation != null) {
            if (password.length < 6) return "Le mot de passe doit contenir au moins 6 caractères."
            if (password != confirmation) return "Les deux mots de passe ne correspondent pas."
        }
        return null
    }
}
