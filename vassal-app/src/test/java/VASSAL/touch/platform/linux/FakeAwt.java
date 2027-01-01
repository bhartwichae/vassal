/*
 *
 * Copyright (c) 2027 by The VASSAL Development Team
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Library General Public
 * License (LGPL) as published by the Free Software Foundation.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Library General Public License for more details.
 *
 * You should have received a copy of the GNU Library General Public
 * License along with this library; if not, copies are available
 * at http://www.opensource.org.
 */

package VASSAL.touch.platform.linux;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DragSourceAdapter;
import java.awt.dnd.DragSourceContext;
import java.awt.dnd.DragSourceDragEvent;
import java.awt.dnd.DragSourceDropEvent;
import java.awt.event.AWTEventListener;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.swing.JPanel;

/**
 * A fake of {@link LinuxEmulatedPointerSource.Awt} and builders for the events that AWT would send, so that the tests of the
 * Tier 1 source need no display.
 */
final class FakeAwt implements LinuxEmulatedPointerSource.Awt {
  static final String XTOOLKIT = "sun.awt.X11.XToolkit";
  /** The screen position of the local origin of every component, so that local and screen coordinates differ. */
  static final int ORIGIN_X = 100;
  static final int ORIGIN_Y = 50;

  /** One registration of an event listener. */
  static final class Registration {
    final AWTEventListener listener;
    final long mask;

    Registration(AWTEventListener listener, long mask) {
      this.listener = listener;
      this.mask = mask;
    }
  }

  final List<Registration> eventListeners = new ArrayList<>();
  final List<DragSourceAdapter> dragListeners = new ArrayList<>();
  /** Every mouse event that was dispatched. */
  final List<MouseEvent> dispatched = new ArrayList<>();
  Supplier<String> toolkit = () -> XTOOLKIT;
  RuntimeException dragListenerFailure;
  long now;
  /** Number of calls of any method of this object. */
  int calls;

  private long when;

  @Override
  public String toolkitClassName() {
    ++calls;
    return toolkit.get();
  }

  @Override
  public void addEventListener(AWTEventListener listener, long eventMask) {
    ++calls;
    eventListeners.add(new Registration(listener, eventMask));
  }

  @Override
  public void removeEventListener(AWTEventListener listener) {
    ++calls;
    eventListeners.removeIf(r -> r.listener == listener);
  }

  @Override
  public void addDragListener(DragSourceAdapter listener) {
    ++calls;
    if (dragListenerFailure != null) {
      throw dragListenerFailure;
    }
    dragListeners.add(listener);
  }

  @Override
  public void removeDragListener(DragSourceAdapter listener) {
    ++calls;
    dragListeners.removeIf(l -> l == listener);
  }

  @Override
  public long nanoTime() {
    ++calls;
    return now;
  }

  /** Gives an event to the registered event listeners, as the toolkit does. */
  void dispatch(AWTEvent e) {
    if (e instanceof MouseEvent) {
      dispatched.add((MouseEvent) e);
    }
    for (final Registration r : List.copyOf(eventListeners)) {
      r.listener.eventDispatched(e);
    }
  }

  private MouseEvent event(Component c, int id, int modifiers, int button, int screenX, int screenY) {
    return new MouseEvent(c, id, ++when, modifiers, screenX - ORIGIN_X, screenY - ORIGIN_Y, screenX, screenY,
      button == MouseEvent.NOBUTTON ? 0 : 1, id == MouseEvent.MOUSE_PRESSED && button == MouseEvent.BUTTON3, button);
  }

  void send(Component c, int id, int modifiers, int button, int screenX, int screenY) {
    dispatch(event(c, id, modifiers, button, screenX, screenY));
  }

  void press(Component c, int x, int y) {
    send(c, MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1, x, y);
  }

  /** X11 gives a drag no button, only the mask of the buttons held. */
  void drag(Component c, int x, int y) {
    send(c, MouseEvent.MOUSE_DRAGGED, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.NOBUTTON, x, y);
  }

  void release(Component c, int x, int y) {
    send(c, MouseEvent.MOUSE_RELEASED, 0, MouseEvent.BUTTON1, x, y);
  }

  void wheel(Component c, int x, int y) {
    dispatch(new MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, ++when, 0, x - ORIGIN_X, y - ORIGIN_Y, x, y, 0, false,
      MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, 1));
  }

  /** The toolkit's first motion notification of a drag. */
  void dragMouseMoved(DragSourceContext dsc) {
    final DragSourceDragEvent e = new DragSourceDragEvent(dsc, DnDConstants.ACTION_MOVE, DnDConstants.ACTION_MOVE,
      InputEvent.BUTTON1_DOWN_MASK, 0, 0);
    for (final DragSourceAdapter l : List.copyOf(dragListeners)) {
      l.dragMouseMoved(e);
    }
  }

  void dragDropEnd(DragSourceContext dsc) {
    final DragSourceDropEvent e = new DragSourceDropEvent(dsc);
    for (final DragSourceAdapter l : List.copyOf(dragListeners)) {
      l.dragDropEnd(e);
    }
  }

  static DragSourceContext dragContext() {
    return mock(DragSourceContext.class);
  }

  static Window window() {
    return mock(Window.class);
  }

  /** A dialog owned by a window: as with a real dialog, its parent is its owner. */
  static Dialog dialogOf(Window owner) {
    final Dialog dialog = mock(Dialog.class);
    when(dialog.getParent()).thenReturn(owner);
    when(dialog.getOwner()).thenReturn(owner);
    return dialog;
  }

  /** A component whose parent is the given container. */
  static JPanel paneIn(Container parent) {
    return new JPanel() {
      private static final long serialVersionUID = 1L;

      @Override
      public Container getParent() {
        return parent;
      }
    };
  }
}
