import { t } from '../core/i18n';
import { card, element, switchRow } from './controls';
import { readStored, writeStored } from './tool-controls';

const defaults = {
  volumeKeys: false,
  awake: false,
  swipe: false,
  swap: false,
  ramp: false,
  low: 20,
  high: 100,
};
const key = 'pro_alarm.controls';
export function alarmControls() {
  return { ...defaults, ...readStored(key, defaults) };
}

export function alarmSettings() {
  const current = alarmControls();
  const volumeKeys = switchRow(t('alarm_volume_snooze'), current.volumeKeys);
  const awake = switchRow(t('timing_keep_screen_on'), current.awake);
  const swipe = switchRow(t('alarm_swipe_controls'), current.swipe);
  const swap = switchRow(t('alarm_random_buttons'), current.swap);
  const ramp = switchRow(t('alarm_volume_ramp'), current.ramp);
  const range = element('fieldset', 'alarm-volume-range');
  const caption = element('legend');
  const [low, high] = [current.low, current.high].map((n, i) => {
    const input = element('input');
    input.type = 'range';
    input.min = '0';
    input.max = '100';
    input.value = String(n);
    input.setAttribute('aria-label', t(i ? 'alarm_volume_max' : 'alarm_volume_min'));
    return input;
  });
  function sync() {
    caption.textContent = t('alarm_volume_ramp_range', low.value, high.value);
    range.hidden = !ramp.input.checked;
  }
  low.oninput = () => {
    if (+low.value > +high.value) high.value = low.value;
    sync();
  };
  high.oninput = () => {
    if (+high.value < +low.value) low.value = high.value;
    sync();
  };
  ramp.input.addEventListener('change', sync);
  range.append(caption, low, high);
  sync();
  return {
    root: card(
      t('alarm_settings'),
      awake.row,
      swipe.row,
      swap.row,
      volumeKeys.row,
      ramp.row,
      range,
    ),
    apply() {
      writeStored(key, {
        volumeKeys: volumeKeys.input.checked,
        awake: awake.input.checked,
        swipe: swipe.input.checked,
        swap: swap.input.checked,
        ramp: ramp.input.checked,
        low: +low.value,
        high: +high.value,
      });
      window.dispatchEvent(new Event('clockmods-timing-change'));
    },
    reset() {
      volumeKeys.input.checked =
        awake.input.checked =
        swipe.input.checked =
        swap.input.checked =
        ramp.input.checked =
          false;
      low.value = '20';
      high.value = '100';
      sync();
    },
  };
}
