package br.com.capixalma.core.domain.input

import kotlinx.coroutines.flow.Flow

/**
 * Ações semânticas, independentes do meio físico. Toque, teclado, switch com
 * varredura e, futuramente, olhar (estimador + dwell) produzem as mesmas ações.
 */
public sealed interface InputAction {
    public data class Select(val targetId: String) : InputAction

    public data class Insert(val text: String) : InputAction

    public data object Delete : InputAction

    public data class Navigate(val direction: Direction) : InputAction

    public data object Confirm : InputAction

    public data object Cancel : InputAction

    /** Pedido explícito do usuário para falar o rascunho. */
    public data object Speak : InputAction

    public data object Stop : InputAction

    public enum class Direction { UP, DOWN, LEFT, RIGHT, NEXT, PREVIOUS }
}

/** Fonte de ações de entrada. Um adaptador nunca fala nem edita diretamente. */
public interface InputAdapter {
    public val events: Flow<InputAction>
}
