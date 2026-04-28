package com.chriskirsch.codex.rdi.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;

import com.chriskirsch.codex.rdi.views.CodexView;

/** Crea un nuevo thread Codex local. */
public class NewThreadHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        try { CodexView.open().newThread(); }
        catch (Exception e) { throw new ExecutionException("No se pudo crear thread Codex", e); }
        return null;
    }
}


