package com.chriskirsch.codex.rdi.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;

import com.chriskirsch.codex.rdi.views.CodexView;

/** Abre la vista Codex. */
public class OpenCodexViewHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        try { CodexView.open(); }
        catch (Exception e) { throw new ExecutionException("No se pudo abrir Codex", e); }
        return null;
    }
}


