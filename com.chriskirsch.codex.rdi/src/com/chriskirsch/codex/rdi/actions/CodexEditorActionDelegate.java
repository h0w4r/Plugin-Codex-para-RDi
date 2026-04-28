package com.chriskirsch.codex.rdi.actions;

import org.eclipse.jface.action.IAction;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.ui.IEditorActionDelegate;
import org.eclipse.ui.IEditorPart;

import com.chriskirsch.codex.rdi.views.CodexView;

/** Acción compatible con com.ibm.etools.systems.editor.editorActions para LPEX. */
public class CodexEditorActionDelegate implements IEditorActionDelegate {
    @Override
    public void setActiveEditor(IAction action, IEditorPart targetEditor) {
        // El contexto real se obtiene desde el editor activo al ejecutar la acción.
    }

    @Override
    public void run(IAction action) {
        try {
            CodexView.open().addActiveEditorToPrompt();
        } catch (Exception e) {
            throw new RuntimeException("No se pudo enviar contexto LPEX a Codex", e);
        }
    }

    @Override
    public void selectionChanged(IAction action, ISelection selection) {
        // La selección se lee desde ITextEditor para evitar inconsistencias con RSE.
    }
}


