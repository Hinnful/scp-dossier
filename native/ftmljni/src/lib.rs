//! Turns page source from the scpfoundation.net API into HTML on the phone.
//! Mirrors what the site does in renderer/__init__.py, without a database.
use ftml::data::{ExpressionResult, PageCallbacks, PageInfo, PageRef, PartialPageInfo};
use ftml::includes::{include, remove_noincludes, FetchedPage, IncludeRef, Includer};
use ftml::prelude::*;
use ftml::render::html::HtmlRender;
use serde::{Deserialize, Serialize};
use std::borrow::Cow;
use std::cell::RefCell;
use std::collections::{BTreeMap, BTreeSet, HashMap};
use std::rc::Rc;

mod expr;

const MAX_INCLUDE_LEVEL: usize = 25;

#[derive(Deserialize)]
pub struct Input {
    pub page: String,
    pub title: String,
    pub source: String,
    #[serde(default)]
    pub tags: Vec<String>,
    /// Pages already downloaded for [[include]]; null means the page does not exist.
    #[serde(default)]
    pub includes: HashMap<String, Option<String>>,
    /// Titles for links written without a label.
    #[serde(default)]
    pub titles: HashMap<String, String>,
    #[serde(default)]
    pub vars: HashMap<String, String>,
}

#[derive(Serialize, Default, Debug)]
pub struct Output {
    pub body: String,
    /// Non-empty when more pages must be downloaded before the text is complete.
    pub missing: Vec<String>,
    pub links: Vec<String>,
    /// md5 of the block -> full HTML of the frame, without the height script.
    pub html: BTreeMap<String, String>,
    pub modules: Vec<String>,
    /// Target of [[module Redirect]].
    pub redirect: Option<String>,
}

#[derive(Default, Debug)]
struct State {
    includes: HashMap<String, Option<String>>,
    titles: HashMap<String, String>,
    vars: HashMap<String, String>,
    missing: RefCell<BTreeSet<String>>,
    links: RefCell<BTreeSet<String>>,
    modules: RefCell<BTreeSet<String>>,
    redirect: RefCell<Option<String>>,
}

pub fn normalize_name(name: &str) -> String {
    let mut out = String::new();
    for c in name.to_lowercase().chars() {
        let t = match c {
            'а' => "a", 'б' => "b", 'в' => "v", 'г' => "g", 'д' => "d", 'е' | 'ё' | 'э' | 'є' => "e",
            'ж' | 'з' => "z", 'и' | 'й' | 'ы' | 'і' | 'ї' => "i", 'к' => "k", 'л' => "l", 'м' => "m",
            'н' => "n", 'о' => "o", 'п' => "p", 'р' => "r", 'с' => "s", 'т' => "t", 'у' | 'ю' => "u",
            'ф' => "f", 'х' => "h", 'ц' | 'ч' => "c", 'я' => "a", 'ь' | 'ъ' => "",
            'a'..='z' | '0'..='9' | '-' | '_' | ':' => { out.push(c); continue }
            _ => { if !out.ends_with('-') { out.push('-') } continue }
        };
        out.push_str(t);
    }
    let parts: Vec<&str> = out.split(':').map(|p| p.trim_matches('-')).filter(|p| !p.is_empty()).collect();
    match parts.as_slice() {
        ["_default", rest @ ..] => rest.join(":"),
        p => p.join(":"),
    }
}

fn apply_template(text: &str, vars: &HashMap<String, String>) -> String {
    let mut out = String::with_capacity(text.len());
    let mut rest = text;
    while let Some(i) = rest.find("%%this|") {
        let after = &rest[i + 7..];
        match after.find("%%") {
            Some(j) if vars.contains_key(&after[..j].to_lowercase()) => {
                out.push_str(&rest[..i]);
                out.push_str(&vars[&after[..j].to_lowercase()]);
                rest = &after[j + 2..];
            }
            _ => {
                out.push_str(&rest[..i + 7]);
                rest = after;
            }
        }
    }
    out.push_str(rest);
    out
}

const FRAME: &str = "<script>(function(){let last=0;function f(){const b=document.body,h=document.documentElement;\
const height=Math.max(b&&b.scrollHeight,b&&b.offsetHeight,h.offsetHeight,b&&b.getBoundingClientRect().height);\
requestAnimationFrame(f);if(last!==height){parent.postMessage({type:'iframe-change-height',payload:{height,id:%ID%}},'*');last=height;}}f();})();</script>\
<style>html,body{margin:0;padding:0;overflow-y:hidden;max-width:100%}img{max-width:100%;height:auto}</style>";

fn escape(s: &str) -> String {
    s.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;").replace('"', "&quot;")
}

#[derive(Debug, Clone)]
struct Cb(Rc<State>);

impl PageCallbacks for Cb {
    fn module_has_body(&self, name: Cow<str>) -> bool {
        matches!(name.to_lowercase().as_str(),
            "css" | "interwiki" | "listpages" | "listusers" | "pagedescription" | "countpages")
    }
    fn render_module<'a>(&self, name: Cow<str>, p: HashMap<Cow<str>, Cow<str>>, body: Cow<str>) -> Cow<'static, str> {
        let name = name.to_lowercase();
        self.0.modules.borrow_mut().insert(name.clone());
        match name.as_str() {
            "css" => Cow::from(format!("<style>{}</style>", body.replace('\u{a0}', " ").replace('<', "\\u003c"))),
            // Lists that only the site's database can build.
            "listpages" | "countpages" | "pagesbytag" | "tagcloud" | "listusers" | "recentposts" | "sitechanges" =>
                Cow::from("<div class=\"app-site-only\">Этот список есть только на сайте</div>"),
            "redirect" => {
                let d = p.iter().find(|(k, _)| k.eq_ignore_ascii_case("destination")).map(|(_, v)| v.to_string());
                *self.0.redirect.borrow_mut() = d;
                Cow::from("")
            }
            _ => Cow::from(""),
        }
    }
    fn render_user<'a>(&self, user: Cow<str>, _avatar: bool) -> Cow<'static, str> {
        let u = user.trim();
        let u = u.strip_prefix("external:").or_else(|| u.strip_prefix("wd:")).unwrap_or(u);
        Cow::from(format!("<span class=\"printuser\">{}</span>", escape(u)))
    }
    fn get_i18n_message<'a>(&self, id: Cow<str>) -> Cow<'static, str> {
        Cow::from(match id.as_ref() {
            "button-copy-clipboard" => "Скопировать",
            "collapsible-open" => "+ открыть блок",
            "collapsible-hide" => "- закрыть блок",
            "table-of-contents" => "Содержание",
            "toc-open" => "Раскрыть",
            "toc-close" => "Свернуть",
            "footnote" => "Сноска",
            "footnote-block-title" => "Сноски",
            "image-context-bad" => "Некорректный адрес изображения",
            _ => "?",
        })
    }
    fn get_html_injected_code<'a>(&self, id: Cow<str>) -> Cow<'static, str> {
        // Reports the frame's height to the page (site: renderer/html.py).
        Cow::from(FRAME.replace("%ID%", &serde_json::to_string(&id).unwrap()))
    }
    fn get_page_info<'a>(&self, refs: &Vec<PageRef<'a>>) -> Vec<PartialPageInfo<'static>> {
        refs.iter().filter_map(|r| {
            let name = r.to_string();
            self.0.links.borrow_mut().insert(name.clone());
            let title = self.0.titles.get(&normalize_name(&name)).cloned();
            Some(PartialPageInfo { page_ref: r.to_owned(), exists: true, title: Some(Cow::from(title.unwrap_or(name))) })
        }).collect()
    }
    fn evaluate_expression<'a>(&self, e: Cow<str>) -> ExpressionResult<'static> { expr::evaluate(&e) }
    fn normalize_page_name<'a>(&self, n: Cow<str>) -> Cow<'static, str> { Cow::from(normalize_name(&n)) }
}

impl<'t> Includer<'t> for Cb {
    type Error = ();
    fn include_pages(&mut self, refs: &[IncludeRef<'t>]) -> Result<Vec<FetchedPage<'t>>, ()> {
        Ok(refs.iter().map(|r| {
            let key = normalize_name(&r.page_ref().to_string());
            let content = match self.0.includes.get(&key) {
                Some(c) => c.as_ref().map(|c| Cow::from(apply_template(c, &self.0.vars))),
                None => { self.0.missing.borrow_mut().insert(key); None }
            };
            FetchedPage { page_ref: r.page_ref().to_owned(), content }
        }).collect())
    }
    fn no_such_include(&mut self, r: &PageRef<'t>) -> Result<Cow<'t, str>, ()> {
        Ok(Cow::from(format!("[[div class=\"error-block\"]]Вставленная страница \"{}\" не загрузилась[[/div]]", r)))
    }
}

/// Old articles link pictures over http, which a page opened over https does not load.
fn secure(s: &str) -> String {
    let mut s = s.to_string();
    for h in ["scpfoundation.net", "www.scpfoundation.net", "files.scpfoundation.net", "scpfoundation.ru", "scp-ru.wikidot.com", "scp-ru.wdfiles.com"] {
        s = s.replace(&format!("http://{h}/local--"), "https://files.scpfoundation.net/local--");
    }
    s
}

pub fn render(input: Input) -> Output {
    let state = Rc::new(State {
        includes: input.includes, titles: input.titles, vars: input.vars, ..Default::default()
    });
    let cb = Cb(state.clone());
    let mut settings = WikitextSettings::from_mode(WikitextMode::Page);
    settings.use_include_compatibility = true;

    let mut text = apply_template(&input.source, &state.vars);
    for _ in 0..MAX_INCLUDE_LEVEL {
        let mut current = text;
        preprocess(&mut current);
        let current = remove_noincludes(&current).to_string();
        let (next, pages) = match include(&current, &settings, cb.clone(), || ()) {
            Ok((t, p)) => (t, p.len()),
            Err(_) => (current.clone(), 0),
        };
        text = next;
        if pages == 0 { break }
    }
    let missing: Vec<String> = state.missing.borrow().iter().cloned().collect();
    if !missing.is_empty() {
        return Output { missing, ..Default::default() };
    }

    let (category, page) = match input.page.split_once(':') {
        Some((c, p)) => (c.to_string(), p.to_string()),
        None => ("_default".to_string(), input.page.clone()),
    };
    let info = PageInfo {
        page: Cow::from(page), category: Some(Cow::from(category)), site: Cow::from("scp-ru"),
        domain: Cow::from("scpfoundation.net"), media_domain: Cow::from("files.scpfoundation.net"),
        title: Cow::from(input.title), alt_title: None, rating: 0.0,
        tags: input.tags.iter().flat_map(|t| {
            let short = t.split_once(':').map(|x| x.1.to_string());
            std::iter::once(t.clone()).chain(short)
        }).map(Cow::from).collect(),
        language: Cow::from("ru"),
    };
    let tokens = tokenize(&text);
    let callbacks = Rc::new(cb);
    let (tree, _) = parse(&tokens, &info, callbacks.clone(), &settings).into();
    let out = HtmlRender.render(&tree, &info, callbacks, &settings);
    let links = state.links.borrow().iter().cloned().collect();
    let modules = state.modules.borrow().iter().cloned().collect();
    let redirect = state.redirect.borrow().clone();
    Output {
        body: secure(&out.body), missing: vec![], links, modules, redirect,
        html: tree.html.iter().map(|h| (format!("{:x}", md5::compute(h.as_bytes())), secure(h))).collect(),
    }
}

pub fn render_json(input: &str) -> String {
    let input: Input = match serde_json::from_str(input) {
        Ok(i) => i,
        Err(e) => return serde_json::json!({ "error": e.to_string() }).to_string(),
    };
    // Deeply nested pages overflow the small stack of an Android worker thread.
    let r = std::thread::Builder::new().stack_size(64 << 20).spawn(move || render(input)).map(|t| t.join());
    match r {
        Ok(Ok(o)) => serde_json::to_string(&o).unwrap(),
        _ => r#"{"error":"render failed"}"#.to_string(),
    }
}

#[no_mangle]
pub extern "system" fn Java_app_scpdossier_data_Ftml_render<'l>(
    mut env: jni::JNIEnv<'l>, _c: jni::objects::JClass<'l>, input: jni::objects::JByteArray<'l>,
) -> jni::sys::jbyteArray {
    let bytes = env.convert_byte_array(&input).unwrap_or_default();
    let out = render_json(&String::from_utf8_lossy(&bytes));
    let _ = &mut env;
    env.byte_array_from_slice(out.as_bytes()).map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn names() {
        assert_eq!(normalize_name("SCP-173"), "scp-173");
        assert_eq!(normalize_name("component:Image Block"), "component:image-block");
        assert_eq!(normalize_name(":scp-ru:component:x"), "scp-ru:component:x");
        assert_eq!(normalize_name("Хаб Объекта"), "hab-obekta");
    }
    fn page(source: &str, includes: &[(&str, &str)]) -> Output {
        render(Input { page: "scp-1".into(), title: "SCP-1".into(), source: source.into(), tags: vec![],
            includes: includes.iter().map(|(k, v)| (k.to_string(), Some(v.to_string()))).collect(),
            titles: HashMap::new(), vars: HashMap::new() })
    }
    #[test]
    fn asks_for_includes_then_renders() {
        assert_eq!(page("[[include component:x a=hello]]", &[]).missing, vec!["component:x"]);
        assert!(page("[[include component:x a=hello]]", &[("component:x", "**{$a}**")]).body.contains("<strong>hello</strong>"));
    }
    #[test]
    fn css_kept_rate_dropped() {
        let o = page("[[module Rate]]\n[[module CSS]]\n.a{color:red}\n[[/module]]\nтекст", &[]);
        assert!(o.body.contains(".a{color:red}") && o.body.contains("текст") && !o.body.contains("рейтинг"));
    }
}
