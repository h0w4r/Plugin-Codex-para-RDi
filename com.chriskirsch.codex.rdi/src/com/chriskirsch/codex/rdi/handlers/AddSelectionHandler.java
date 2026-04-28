package com.chriskirsch.codex.rdi.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;

import com.chriskirsch.codex.rdi.views.CodexView;

/** Agrega selección/editor activo como contexto. */
public class AddSelectionHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        try { CodexView.open().addActiveEditorToPrompt(); }
        catch (Exception e) { throw new ExecutionException("No se pudo agregar contexto", e); }
        return null;
    }
}


