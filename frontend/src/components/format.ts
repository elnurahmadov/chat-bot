export function formatTime(iso: string | null | undefined): string {
  if (!iso) {
    return '';
  }
  return new Date(iso).toLocaleString('az-AZ', { dateStyle: 'short', timeStyle: 'short' });
}
