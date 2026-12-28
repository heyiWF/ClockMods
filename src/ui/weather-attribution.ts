import { t } from '../core/i18n';
import { scriptText } from '../format/script-text';
import { element } from './controls';

/** Keep the provider mark beside its name, within the localized sentence. */
export function weatherAttribution(): HTMLAnchorElement {
  const badge = element('a', 'weather-attribution');
  badge.href = 'https://www.qweather.com';
  badge.target = '_blank';
  badge.rel = 'noopener';
  badge.setAttribute('aria-label', t('weather_attribution'));

  const logo = element('img');
  logo.src = './icons/qweather.svg';
  logo.alt = '';
  const provider = element('span', 'weather-provider');
  provider.append(logo, scriptText(document, t('weather_attribution_brand')));
  const label = element('span', 'weather-attribution-label');
  label.append(scriptText(document, t('weather_attribution_prefix')), provider);
  badge.append(label);
  return badge;
}
