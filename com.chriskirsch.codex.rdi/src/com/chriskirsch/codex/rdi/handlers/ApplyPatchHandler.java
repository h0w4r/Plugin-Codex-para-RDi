package com.chriskirsch.codex.rdi.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;

import com.chriskirsch.codex.rdi.views.CodexView;

/** Aplica el último patch propuesto al editor activo. */
public class ApplyPatchHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        try { CodexView.open().applyLastPatch(false); }
        catch (Exception e) { throw new ExecutionException("No se pudo aplicar patch", e); }
        return null;
    }
}


