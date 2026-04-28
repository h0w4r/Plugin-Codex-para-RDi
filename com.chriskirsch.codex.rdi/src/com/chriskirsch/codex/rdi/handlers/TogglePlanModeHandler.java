package com.chriskirsch.codex.rdi.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;

import com.chriskirsch.codex.rdi.views.CodexView;

/** Alterna entre modo Plan y Agent. */
public class TogglePlanModeHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        try { CodexView.open().togglePlanMode(); }
        catch (Exception e) { throw new ExecutionException("No se pudo alternar modo Plan", e); }
        return null;
    }
}


