import type { VNode } from 'preact';
import { expect, it, vi } from 'vitest';
import { ReadModelNotice } from '../../src/ui/modelCard';

it('offers a new check when the model check fails', () => {
  const retry = vi.fn();
  const notice = ReadModelNotice({ gate: { kind: 'error', reason: 'check_failed', message: 'check failed' }, onGet: retry })!;
  const children = notice.props.children as Array<VNode<{ children: string; onClick?: () => void }> | false>;
  const [line] = children;
  expect(line && line.props.children).toBe('Could not check the model. Try again.');
  const button = children.find((child) => child && child.props.children === 'Check again');
  expect(button).toBeTruthy();
  if (button) button.props.onClick?.();
  expect(retry).toHaveBeenCalledOnce();
});
